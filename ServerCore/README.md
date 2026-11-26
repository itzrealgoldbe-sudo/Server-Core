# ServerCore

Your own all-in-one plugin for **Paper 26.3**: Shop, Sell, Auction House, Scoreboard, Teams, Homes, and a built-in Economy.

## Build the .jar

1. Install **JDK 25** (e.g. from adoptium.net) and **Maven** (maven.apache.org).
2. Open a terminal in this folder and run:
   ```
   mvn package
   ```
3. Your plugin is `target/ServerCore-1.0.0.jar`. Drop it in your server's `plugins/` folder and restart.

> Building in IntelliJ IDEA also works: File → Open → this folder → run the Maven `package` goal.

## Commands

| Command | What it does | Permission (default) |
|---|---|---|
| `/shop` | Category shop GUI. Left-click buy 1, Shift-left buy a stack, Right-click sell 1, Shift-right sell all | servercore.shop (everyone) |
| `/sell` | Opens a chest; put items in, close it, they're sold | servercore.sell (everyone) |
| `/sell hand` / `/sell all` | Sell held item / everything sellable | servercore.sell |
| `/ah` | Browse the auction house | servercore.auction (everyone) |
| `/ah sell <price>` | List the item in your hand (`1k`, `2.5m` work) | servercore.auction |
| `/ah mine` | Your listings, click to cancel | servercore.auction |
| `/ah claim` | Collect expired/returned items | servercore.auction |
| `/sethome [name]` | Set a home (max **3**, default name `home`) | servercore.home (everyone) |
| `/home [name]` | Teleport home (3s warmup, cancels if you move) | servercore.home |
| `/delhome <name>` / `/homes` | Delete / list (clickable) homes | servercore.home |
| `/team ...` | create, invite, join, leave, kick, promote, demote, transfer, info, list, chat, sethome, home, pvp, color, rename, disband | servercore.team (everyone) |
| `/balance [player]`, `/pay <player> <amt>`, `/baltop` | Money | everyone |
| `/eco give/take/set <player> <amt>` | Admin money control | servercore.eco (op) |
| `/sidebar` (`/sb`) | Hide/show your scoreboard | servercore.sidebar (everyone) |
| `/servercore reload` | Reload config.yml and shop.yml | servercore.admin (op) |

### Extra permissions
- `servercore.homes.<number>`: more homes, e.g. `servercore.homes.5` for VIPs
- `servercore.auction.limit.<number>`: more auction listings, e.g. `servercore.auction.limit.20`
- `servercore.teleport.bypassdelay`: instant /home and /team home (op by default)

## Customising

Everything is in `plugins/ServerCore/`:

- **config.yml**: every message, the scoreboard title/lines, auction tax/duration/limits, team settings, home limit, teleport delay. Text uses MiniMessage (`<red>`, `<bold>`, `<gradient:gold:yellow>`, `<#ff8800>` …).
- **shop.yml**: shop categories, items and buy/sell prices. Add an item like `DIAMOND: { buy: 150, sell: 40 }`.
- Data files (created automatically): `balances.yml`, `auctions.yml`, `homes.yml`, `teams.yml`.

Run `/servercore reload` after editing config.yml or shop.yml.

### Scoreboard placeholders
`<player> <balance> <online> <max> <world> <ping> <kills> <deaths> <listings> <homes> <team> <date> <x> <y> <z>`

## Notes
- The plugin has its own economy, so **don't run EssentialsX Economy or Vault economy alongside it**, or players will have two different balances.
- The scoreboard gives each player their own sidebar. Other plugins that change nametags with scoreboard teams may conflict with it.
- Auction sales tax is taken from the seller's earnings. Sellers who are offline get paid anyway and see a message when they log in.
