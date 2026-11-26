package com.yourserver.servercore;

import com.yourserver.servercore.auction.AuctionCommand;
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

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Text.init(getConfig());

        economy = new Economy(this);
        shop = new ShopManager(this);
        sellService = new SellService(this);
        auctions = new AuctionManager(this);
        homes = new HomeManager(this);
        teams = new TeamManager(this);
        teleporter = new Teleporter(this);
        scoreboards = new ScoreboardManager(this);

        economy.load();
        shop.load();
        auctions.load();
        homes.load();
        teams.load();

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
        register("sidebar", (sender, cmd, label, args) -> {
            if (sender instanceof Player p) Text.send(p, scoreboards.toggle(p) ? "scoreboard-on" : "scoreboard-off");
            else Text.send(sender, "players-only");
            return true;
        });
        register("servercore", (sender, cmd, label, args) -> {
            if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
                reloadAll();
                Text.send(sender, "reloaded");
            } else {
                sender.sendMessage(Text.parse("<gold>ServerCore <gray>v" + getPluginMeta().getVersion() + " <dark_gray>- <yellow>/servercore reload"));
            }
            return true;
        });

        Bukkit.getPluginManager().registerEvents(new MenuListener(), this);
        Bukkit.getPluginManager().registerEvents(new TeamListener(this), this);
        Bukkit.getPluginManager().registerEvents(teleporter, this);
        Bukkit.getPluginManager().registerEvents(this, this);

        for (Player p : Bukkit.getOnlinePlayers()) economy.ensureAccount(p.getUniqueId());
        scoreboards.start();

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
        reloadConfig();
        Text.init(getConfig());
        shop.load();
        scoreboards.start();
    }

    private void saveAll() {
        if (economy != null) economy.save();
        if (auctions != null) auctions.save();
        if (homes != null) homes.save();
        if (teams != null) teams.save();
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
}
