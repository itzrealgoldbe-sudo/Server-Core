package com.yourserver.servercore;

import com.yourserver.servercore.auction.AuctionCommand;
import com.yourserver.servercore.bounty.BountyManager;
import com.yourserver.servercore.chat.ChatFilter;
import com.yourserver.servercore.chat.TabListManager;
import com.yourserver.servercore.combat.CombatManager;
import com.yourserver.servercore.spawners.SpawnerStorage;
import com.yourserver.servercore.stats.LeaderboardMenu;
import com.yourserver.servercore.stats.StatsManager;
import com.yourserver.servercore.staff.StaffManager;
import com.yourserver.servercore.teleport.RtpCommand;
import com.yourserver.servercore.teleport.TpaManager;
import com.yourserver.servercore.auction.AuctionManager;
import com.yourserver.servercore.economy.Economy;
import com.yourserver.servercore.economy.EconomyCommands;
import com.yourserver.servercore.gui.MenuListener;
import com.yourserver.servercore.homes.HomeCommands;
import com.yourserver.servercore.homes.HomeManager;
import com.yourserver.servercore.scoreboard.ScoreboardManager;
import com.yourserver.servercore.sell.SellCommand;
import com.yourserver.servercore.sell.SellMenu;
import com.yourserver.servercore.sell.SellService;
import com.yourserver.servercore.shop.ShopCommand;
import com.yourserver.servercore.shop.ShopManager;
import com.yourserver.servercore.spawners.SpawnerManager;
import com.yourserver.servercore.teams.TeamCommand;
import com.yourserver.servercore.teams.TeamListener;
import com.yourserver.servercore.teams.TeamManager;
import com.yourserver.servercore.util.Teleporter;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class ServerCore extends JavaPlugin implements Listener {

    private Economy economy;
    private ShopManager shop;
    private SellService sellService;
    private ScoreboardManager scoreboards;
    private AuctionManager auctions;
    private HomeManager homes;
    private TeamManager teams;
    private Teleporter teleporter;
    private SpawnerManager spawners;
    private BountyManager bounties;
    private StaffManager staff;
    private StatsManager stats;
    private CombatManager combat;
    private TabListManager tabList;
    private ChatFilter chatFilter;
    private SpawnerStorage spawnerStorage;

    @Override
    public void onEnable() {
        // Replace old config.yml / shop.yml with the ones inside this jar when the jar's are newer.
        updateResource("config.yml");
        updateResource("shop.yml");
        repairResource("config.yml");
        repairResource("shop.yml");
        saveDefaultConfig();
        fillMissingConfig();
        Text.init(getConfig());

        economy = new Economy(this);
        spawners = new SpawnerManager(this);
        shop = new ShopManager(this);
        sellService = new SellService(this);
        auctions = new AuctionManager(this);
        homes = new HomeManager(this);
        teams = new TeamManager(this);
        teleporter = new Teleporter(this);
        bounties = new BountyManager(this);
        staff = new StaffManager(this);
        stats = new StatsManager(this);
        combat = new CombatManager(this);
        tabList = new TabListManager(this);
        chatFilter = new ChatFilter(this);
        spawnerStorage = new SpawnerStorage(this);
        scoreboards = new ScoreboardManager(this);

        economy.load();
        shop.load();
        auctions.load();
        homes.load();
        teams.load();
        bounties.load();
        stats.load();
        spawnerStorage.load();
        spawnerStorage.loadLoot();
        chatFilter.load();

        EconomyCommands ecoCmds = new EconomyCommands(this);
        HomeCommands homeCmds = new HomeCommands(this);
        register("balance", ecoCmds);
        register("pay", ecoCmds);
        register("baltop", ecoCmds);
        register("eco", ecoCmds);
        register("shop", new ShopCommand(this));
        register("sell", new SellCommand(this));
        register("auction", new AuctionCommand(this));
        register("sethome", homeCmds);
        register("home", homeCmds);
        register("delhome", homeCmds);
        register("homes", homeCmds);
        register("team", new TeamCommand(this));
        TpaManager tpa = new TpaManager(this);
        register("tpa", tpa);
        register("tpahere", tpa);
        register("tpaccept", tpa);
        register("tpdeny", tpa);
        register("rtp", new RtpCommand(this));
        register("bounty", bounties);
        register("vanish", staff);
        register("freeze", staff);
        register("invsee", staff);
        Bukkit.getPluginManager().registerEvents(tpa, this);
        Bukkit.getPluginManager().registerEvents(bounties, this);
        Bukkit.getPluginManager().registerEvents(staff, this);
        Bukkit.getPluginManager().registerEvents(stats, this);
        Bukkit.getPluginManager().registerEvents(combat, this);
        Bukkit.getPluginManager().registerEvents(chatFilter, this);
        register("leaderboard", (sender, cmd, label, args) -> {
            if (sender instanceof Player p) new LeaderboardMenu(this, p).open(p);
            else Text.send(sender, "players-only");
            return true;
        });
        Bukkit.getPluginManager().registerEvents(new com.yourserver.servercore.staff.CommandBlocker(this), this);
        register("sidebar", (sender, cmd, label, args) -> {
            if (sender instanceof Player p) Text.send(p, scoreboards.toggle(p) ? "scoreboard-on" : "scoreboard-off");
            else Text.send(sender, "players-only");
            return true;
        });
        register("rules", (sender, cmd, label, args) -> {
            for (String line : getConfig().getStringList("rules")) sender.sendMessage(Text.parse(line));
            return true;
        });
        register("servercore", (sender, cmd, label, args) -> {
            if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
                reloadAll();
                Text.send(sender, "reloaded");
            } else if (args.length >= 3 && args[0].equalsIgnoreCase("spawner")) {
                giveSpawner(sender, args);
            } else {
                sender.sendMessage(Text.parse("<gold>ServerCore <gray>v" + getPluginMeta().getVersion() + " <dark_gray>- <yellow>/servercore reload <dark_gray>| <yellow>/servercore spawner <player> <mob> [amount]"));
            }
            return true;
        });

        Bukkit.getPluginManager().registerEvents(new MenuListener(), this);
        Bukkit.getPluginManager().registerEvents(new TeamListener(this), this);
        Bukkit.getPluginManager().registerEvents(teleporter, this);
        Bukkit.getPluginManager().registerEvents(spawners, this);
        Bukkit.getPluginManager().registerEvents(this, this);

        for (Player p : Bukkit.getOnlinePlayers()) economy.ensureAccount(p.getUniqueId());
        scoreboards.start();
        stats.start();
        combat.start();
        tabList.start();
        long spawnerTicks = Math.max(5, getConfig().getInt("spawner-stacking.loot-interval-seconds", 30)) * 20L;
        Bukkit.getScheduler().runTaskTimer(this, spawnerStorage::tick, spawnerTicks, spawnerTicks);

        // Expire auctions every minute, autosave data on a timer.
        Bukkit.getScheduler().runTaskTimer(this, auctions::tickExpiry, 20L * 60, 20L * 60);
        long autosave = Math.max(10, getConfig().getInt("autosave-seconds", 60)) * 20L;
        Bukkit.getScheduler().runTaskTimer(this, this::saveAll, autosave, autosave);

        getLogger().info("ServerCore enabled: shop, sell, auction, scoreboard, teams, homes, economy.");
    }

    @Override
    public void onDisable() {
        // Sell anything left in open sell GUIs so items aren't lost on shutdown.
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof SellMenu menu) {
                menu.process(p);
                p.closeInventory();
            }
        }
        if (scoreboards != null) scoreboards.stop();
        saveAll();
    }

    public void reloadAll() {
        repairResource("config.yml");
        repairResource("shop.yml");
        fillMissingConfig();
        Text.init(getConfig());
        shop.load();
        scoreboards.start();
        tabList.start();
        chatFilter.load();
        spawnerStorage.loadLoot();
        for (Player p : Bukkit.getOnlinePlayers()) p.updateCommands();
    }

    private void saveAll() {
        if (economy != null) economy.save();
        if (auctions != null) auctions.save();
        if (homes != null) homes.save();
        if (teams != null) teams.save();
        if (bounties != null) bounties.save();
        if (stats != null) stats.save();
        if (spawnerStorage != null) spawnerStorage.save();
    }

    /**
     * If a .yml file can't be read (bad spacing, a broken paste, a tab), keep it as a backup
     * and write a fresh working copy from inside the jar, so the plugin never runs on a broken file.
     */
    private void repairResource(String name) {
        java.io.File file = new java.io.File(getDataFolder(), name);
        if (!file.exists()) return;
        try {
            new org.bukkit.configuration.file.YamlConfiguration().load(file);
        } catch (Exception e) {
            String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date());
            java.io.File backup = new java.io.File(getDataFolder(), name.replace(".yml", "-broken-" + stamp + ".yml"));
            if (file.renameTo(backup)) {
                saveResource(name, false);
                getLogger().warning(name + " had a mistake in it and couldn't be read, so a fresh one was made. "
                        + "Your old file was saved as " + backup.getName() + ". Problem: " + e.getMessage());
            }
        }
    }

    /** Adds any settings or messages missing from config.yml (e.g. deleted lines), keeping everything else. */
    private void fillMissingConfig() {
        reloadConfig();
        org.bukkit.configuration.file.FileConfiguration cfg = getConfig();
        org.bukkit.configuration.Configuration defaults = cfg.getDefaults();
        if (defaults == null) return;
        int added = 0;
        for (String key : defaults.getKeys(true)) {
            if (defaults.isConfigurationSection(key)) continue;
            if (!cfg.contains(key, true)) {
                cfg.set(key, defaults.get(key));
                added++;
            }
        }
        if (added > 0) {
            saveConfig();
            getLogger().info("Added " + added + " missing line(s) back into config.yml.");
        }
        Text.init(cfg);
    }

    /**
     * If the file on disk has a lower "config-version" than the copy inside the jar,
     * back up the old one (e.g. shop-old-v1.yml) and write the new one.
     */
    private void updateResource(String name) {
        java.io.File file = new java.io.File(getDataFolder(), name);
        if (!file.exists()) return;
        int current = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file).getInt("config-version", 0);
        int bundled;
        try (java.io.InputStream in = getResource(name)) {
            if (in == null) return;
            bundled = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getInt("config-version", 0);
        } catch (java.io.IOException e) {
            return;
        }
        if (bundled <= current) return;
        java.io.File backup = new java.io.File(getDataFolder(), name.replace(".yml", "-old-v" + current + ".yml"));
        if (backup.exists()) backup.delete();
        if (!file.renameTo(backup)) {
            getLogger().warning("Could not back up " + name + ", leaving it as it is.");
            return;
        }
        saveResource(name, false);
        getLogger().info("Updated " + name + " to version " + bundled + " (old one saved as " + backup.getName() + ").");
    }

    private void register(String name, CommandExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().severe("Command /" + name + " is missing from plugin.yml");
            return;
        }
        command.setExecutor(executor);
        if (executor instanceof TabCompleter completer) command.setTabCompleter(completer);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        economy.ensureAccount(p.getUniqueId());
        scoreboards.setup(p);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline()) auctions.notifyJoin(p);
        }, 40L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        scoreboards.remove(event.getPlayer());
    }

    public Economy economy() { return economy; }
    public ShopManager shop() { return shop; }
    public SellService sellService() { return sellService; }
    public ScoreboardManager scoreboards() { return scoreboards; }
    public AuctionManager auctions() { return auctions; }
    public HomeManager homes() { return homes; }
    public TeamManager teams() { return teams; }
    public Teleporter teleporter() { return teleporter; }
    public SpawnerManager spawners() { return spawners; }
    public BountyManager bounties() { return bounties; }
    public StaffManager staff() { return staff; }
    public StatsManager stats() { return stats; }
    public CombatManager combat() { return combat; }
    public SpawnerStorage spawnerStorage() { return spawnerStorage; }

    /** /servercore spawner <player> <mob> [amount] */
    private void giveSpawner(org.bukkit.command.CommandSender sender, String[] args) {
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            Text.send(sender, "player-not-found", Text.ph("player", args[1]));
            return;
        }
        org.bukkit.entity.EntityType type = spawners.parse(args[2]);
        if (type == null) {
            Text.send(sender, "spawner-bad-mob", Text.ph("mob", args[2]));
            return;
        }
        int amount = 1;
        if (args.length >= 4) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
            } catch (NumberFormatException ignored) {}
        }
        for (org.bukkit.inventory.ItemStack left : target.getInventory().addItem(spawners.createItem(type, amount)).values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), left);
        }
        Text.send(sender, "spawner-given", Text.ph("player", target.getName()), Text.ph("amount", amount),
                Text.ph("mob", SpawnerManager.pretty(type)));
    }
}
