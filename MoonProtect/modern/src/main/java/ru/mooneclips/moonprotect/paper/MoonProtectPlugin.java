package ru.mooneclips.moonprotect.paper;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import ru.mooneclips.moonprotect.model.*;
import ru.mooneclips.moonprotect.registry.ClaimRegistry;
import ru.mooneclips.moonprotect.storage.FlatFileClaimRepository;
import java.io.File;
import java.io.IOException;
import java.util.*;

public final class MoonProtectPlugin extends JavaPlugin implements Listener {
 private final ClaimRegistry claims=new ClaimRegistry();
 private final Map<UUID,UUID> selected=new HashMap<>();
 private final Set<UUID> intro=new HashSet<>();
 private FlatFileClaimRepository repository;
 @Override public void onEnable(){
  saveDefaultConfig(); repository=new FlatFileClaimRepository(new File(getDataFolder(),"claims.db"));
  try{for(ClaimRecord c:repository.loadAll())if(!claims.add(c))throw new IOException("Invalid stored claim "+c.getId());}
  catch(Exception ex){getLogger().severe("Claim data load failed; disabling plugin.");ex.printStackTrace();Bukkit.getPluginManager().disablePlugin(this);return;}
  Objects.requireNonNull(getCommand("pr")).setExecutor((s,c,l,a)->{if(s instanceof Player p)openMain(p);else s.sendMessage("Players only.");return true;});
  Bukkit.getPluginManager().registerEvents(this,this);\n  Bukkit.getPluginManager().registerEvents(new ClaimPvpListener(claims),this);
  Bukkit.getScheduler().runTaskTimer(this,this::maintenance,20L,1200L);
  getLogger().info("MoonProtect Paper 1.21.4 enabled; "+claims.snapshot().size()+" claims loaded.");
 }
 @Override public void onDisable(){if(repository!=null)for(ClaimRecord c:claims.snapshot())save(c);}
 private void save(ClaimRecord c){try{repository.save(c);}catch(IOException e){getLogger().severe("Save failed: "+e.getMessage());}}
 private void remove(ClaimRecord c){try{repository.delete(c.getId());claims.remove(c.getId());}catch(IOException e){getLogger().severe("Delete failed: "+e.getMessage());}}
 private boolean admin(Player p){return p.hasPermission("moonprotect.admin");}
 private ClaimRecord at(Block b){return claims.findAt(b.getWorld().getUID(),b.getX(),b.getY(),b.getZ());}
 private boolean allowed(Player p,ClaimRecord c,ClaimPermission perm){return admin(p)||c.getOwnerId().equals(p.getUniqueId())||c.hasPermission(p.getUniqueId(),perm);}
 private ProtectionTier tier(Material m){return switch(m){case IRON_BLOCK->ProtectionTier.IRON;case GOLD_BLOCK->ProtectionTier.GOLD;case DIAMOND_BLOCK->ProtectionTier.DIAMOND;case EMERALD_BLOCK->ProtectionTier.EMERALD;case NETHERITE_BLOCK->ProtectionTier.NETHERITE;default->null;};}
 private boolean anchor(ClaimRecord c,Block b){return c.getAnchorX()==b.getX()&&c.getAnchorY()==b.getY()&&c.getAnchorZ()==b.getZ();}
 @EventHandler(ignoreCancelled=true) public void place(BlockPlaceEvent e){
  Player p=e.getPlayer();Block b=e.getBlockPlaced();ClaimRecord c=at(b);
  if(c!=null&&!allowed(p,c,ClaimPermission.BUILD)){e.setCancelled(true);return;}
  ProtectionTier t=tier(b.getType());if(t==null)return;
  if(c!=null){e.setCancelled(true);return;}
  ClaimRecord created=new ClaimRecord(UUID.randomUUID(),p.getUniqueId(),t,ClaimBounds.aroundBlock(b.getWorld().getUID(),b.getX(),b.getY(),b.getZ(),t.getSize()),b.getX(),b.getY(),b.getZ(),System.currentTimeMillis());
  if(!claims.add(created)){e.setCancelled(true);p.sendMessage("§cMoonProtect: пересечение или лимит 5 приватов.");return;}
  try{repository.save(created);}catch(IOException ex){claims.remove(created.getId());e.setCancelled(true);p.sendMessage("§cMoonProtect: ошибка сохранения.");return;}
  p.sendMessage("§dMoonProtect §7» §fПриват создан: "+t.getSize()+"×"+t.getSize()+"×"+t.getSize());sound(p,Sound.ENTITY_PLAYER_LEVELUP);
 }
 @EventHandler(ignoreCancelled=true) public void breakBlock(BlockBreakEvent e){
  Block b=e.getBlock();Player p=e.getPlayer();ClaimRecord c=at(b);
  if(c==null){if(tier(b.getType())!=null)e.setCancelled(true);return;}
  if(anchor(c,b)){if(!c.getOwnerId().equals(p.getUniqueId())&&!admin(p)){e.setCancelled(true);return;}remove(c);p.sendMessage("§dMoonProtect §7» §fПриват удалён.");return;}
  if(!allowed(p,c,ClaimPermission.BREAK))e.setCancelled(true);
 }
 @EventHandler(ignoreCancelled=true) public void interact(PlayerInteractEvent e){
  Block b=e.getClickedBlock();if(b==null||!e.getAction().isRightClick())return;
  Player p=e.getPlayer();ClaimRecord c=at(b);if(c==null)return;
  if(anchor(c,b)&&c.getTier()==ProtectionTier.NETHERITE&&c.getOwnerId().equals(p.getUniqueId())){
   ItemStack hand=p.getInventory().getItemInMainHand();
   if(hand.getType()==Material.NETHERITE_SCRAP){int n=hand.getAmount();c.setProtectedUntil(Math.max(System.currentTimeMillis(),c.getProtectedUntil())+n*3600000L);c.setDecayStartedAt(0);hand.setAmount(0);save(c);p.sendMessage("§dMoonProtect §7» §fЗащита продлена на "+n+" ч.");e.setCancelled(true);return;}
   openMaintenance(p,c);e.setCancelled(true);return;
  }
  Material m=b.getType();boolean container=m.name().contains("CHEST")||m.name().contains("BARREL")||m.name().contains("SHULKER")||m==Material.HOPPER||m.name().contains("FURNACE");
  boolean mechanism=m.name().contains("DOOR")||m.name().contains("GATE")||m.name().contains("BUTTON")||m==Material.LEVER||m.name().contains("TRAPDOOR");
  ClaimPermission perm=container?ClaimPermission.CONTAINERS:mechanism?ClaimPermission.DOORS_AND_MECHANISMS:ClaimPermission.ENTITY_INTERACTION;
  if(!allowed(p,c,perm))e.setCancelled(true);
 }
 @EventHandler(ignoreCancelled=true) public void explosion(EntityExplodeEvent e){
  Set<ClaimRecord> hit=new HashSet<>();for(Block b:e.blockList()){ClaimRecord c=at(b);if(c!=null)hit.add(c);}
  for(ClaimRecord c:hit){
   if(c.getTier()==ProtectionTier.NETHERITE){e.blockList().removeIf(b->at(b)==c);continue;}
   if(c.getTier()==ProtectionTier.EMERALD){c.setBlastDurability(c.getBlastDurability()-1);save(c);if(c.getBlastDurability()>0)e.blockList().removeIf(b->at(b)==c);else if(e.blockList().stream().anyMatch(b->anchor(c,b)))remove(c);else e.blockList().removeIf(b->at(b)==c);}
   else if(e.blockList().stream().anyMatch(b->anchor(c,b)))remove(c);
   else e.blockList().removeIf(b->at(b)==c);
  }
 }
 @EventHandler public void quit(PlayerQuitEvent e){intro.remove(e.getPlayer().getUniqueId());selected.remove(e.getPlayer().getUniqueId());}
 private void openMain(Player p){
  if(intro.add(p.getUniqueId())){sound(p,Sound.BLOCK_BEACON_ACTIVATE);p.sendTitle("§d☾ MOONECLIPS","§fMOONPROTECT",10,35,10);Bukkit.getScheduler().runTaskLater(this,()->mainMenu(p),28L);}
  else mainMenu(p);
 }
 private void mainMenu(Player p){Inventory i=Bukkit.createInventory(null,27,Component.text("☾ MoonProtect"));fill(i);i.setItem(10,new ItemStack(Material.IRON_BLOCK));i.setItem(12,new ItemStack(Material.PLAYER_HEAD));i.setItem(14,new ItemStack(Material.COMPARATOR));i.setItem(16,new ItemStack(Material.NETHERITE_SCRAP));i.setItem(22,new ItemStack(Material.BOOK));p.openInventory(i);sound(p,Sound.BLOCK_AMETHYST_BLOCK_CHIME);}
 private void openMaintenance(Player p,ClaimRecord c){Inventory i=Bukkit.createInventory(null,27,Component.text("MoonProtect • Обслуживание"));fill(i);long left=Math.max(0,c.getProtectedUntil()-System.currentTimeMillis());i.setItem(11,named(Material.CLOCK,"§dЗащита: "+(left/3600000)+" ч"));i.setItem(13,named(Material.NETHERITE_SCRAP,"§fДержите скрап и нажмите ПКМ по блоку"));i.setItem(15,named(Material.AMETHYST_SHARD,"§fСтадия распада: "+stage(c)));p.openInventory(i);}
 private int stage(ClaimRecord c){if(c.getProtectedUntil()>System.currentTimeMillis()||c.getDecayStartedAt()==0)return 6;return Math.max(0,6-(int)((System.currentTimeMillis()-c.getDecayStartedAt())/600000L));}
 private void maintenance(){long now=System.currentTimeMillis();for(ClaimRecord c:claims.snapshot())if(c.getTier()==ProtectionTier.NETHERITE){if(c.getProtectedUntil()>0&&now>=c.getProtectedUntil()&&c.getDecayStartedAt()==0){c.setDecayStartedAt(now);save(c);}if(c.getDecayStartedAt()>0&&now-c.getDecayStartedAt()>=3600000L){org.bukkit.World w=Bukkit.getWorld(c.getBounds().getWorldId());if(w!=null)w.getBlockAt(c.getAnchorX(),c.getAnchorY(),c.getAnchorZ()).setType(Material.AIR);remove(c);}}}
 private void fill(Inventory i){ItemStack pane=named(Material.BLACK_STAINED_GLASS_PANE," ");for(int n=0;n<i.getSize();n++)i.setItem(n,pane);}
 private ItemStack named(Material m,String s){ItemStack x=new ItemStack(m);var meta=x.getItemMeta();meta.setDisplayName(s);x.setItemMeta(meta);return x;}
 private void sound(Player p,Sound s){if(getConfig().getBoolean("sounds.enabled",true))p.playSound(p.getLocation(),s,getConfig().getInt("sounds.volume",70)/100f,1f);}
 @EventHandler public void click(InventoryClickEvent e){if(!(e.getWhoClicked() instanceof Player p))return;String title=e.getView().getTitle();if(!title.contains("MoonProtect"))return;e.setCancelled(true);if(e.getCurrentItem()==null)return;int slot=e.getRawSlot();
  if(title.contains("Обслуживание")){p.closeInventory();return;}
  if(slot==10)openClaims(p);else if(slot==12)openMembersMenu(p);else if(slot==14)openPermissionMenu(p);else if(slot==16){ClaimRecord c=claims.snapshot().stream().filter(x->x.getOwnerId().equals(p.getUniqueId())&&x.getTier()==ProtectionTier.NETHERITE).findFirst().orElse(null);if(c!=null)openMaintenance(p,c);else p.sendMessage("§cУ вас нет незеритового привата.");}
  else if(slot==22)p.sendMessage("§dMoonProtect §7» §fЛимит: 5 приватов. Размеры: 5, 7, 10, 15 и 20 блоков.");
  else if(title.contains("Мои приваты")&&slot<45){List<ClaimRecord> own=claims.snapshot().stream().filter(c->c.getOwnerId().equals(p.getUniqueId())||admin(p)).toList();if(slot<own.size()){selected.put(p.getUniqueId(),own.get(slot).getId());p.sendMessage("§dMoonProtect §7» §fВыбран приват "+own.get(slot).getId());}}
  else if(slot==22)mainMenu(p);
 }
 private void openClaims(Player p){Inventory i=Bukkit.createInventory(null,54,Component.text("MoonProtect • Мои приваты"));fill(i);int n=0;for(ClaimRecord c:claims.snapshot())if(c.getOwnerId().equals(p.getUniqueId())||admin(p)){if(n>=45)break;i.setItem(n++,named(Material.valueOf(c.getTier().getMaterialName()),"§d"+c.getTier().name()+" §7"+c.getTier().getSize()+"³"));}i.setItem(49,named(Material.ARROW,"§fНазад"));p.openInventory(i);}
 private void openMembersMenu(Player p){p.sendMessage("§dMoonProtect §7» §fВыберите приват в меню «Мои приваты»; управление участниками будет доступно в следующем интерфейсном этапе.");openClaims(p);}
 private void openPermissionMenu(Player p){p.sendMessage("§dMoonProtect §7» §fСначала выберите приват в меню «Мои приваты».");openClaims(p);}
 @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTitle().contains("MoonProtect"))e.setCancelled(true);}
}