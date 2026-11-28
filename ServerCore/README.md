# ServerCore — TwinksSMP

One all-in-one plugin for **Paper 26.3**, built for a DonutSMP-style sword SMP.
Full price list: `PRICES.csv` (open it in Excel or Google Sheets).

## Build the .jar
Upload this folder to GitHub → **Actions** builds it → download **ServerCore-jar** → put `ServerCore-1.0.0.jar` in `plugins/`.
(Or locally: JDK 25 + Maven, run `mvn package`, the jar is in `target/`.)

After updating, delete `plugins/ServerCore/config.yml` and `shop.yml` once so the new settings get created.

---

## Economy
- Start with $100. `/bal [player]`, `/pay <player> <amount>` (`5k`, `2.5m` work), `/baltop`
- Admin: `/eco give|take|set <player> <amount>`

## Shop — `/shop` (farm economy)
- 6 categories, 119 items: PvP Gear, Farming, Food, Mob Drops, Wood, Redstone
- Every item in the shop can be sold back; ores, totems, blaze rods etc. are not for sale but still sell with `/sell`
- Sea pickles: buy $20, sell $5 (pickle farms)
- Left-click buy 1 · Shift-left buy a stack · Right-click sell 1 · Shift-right sell all
- Nothing can be bought, crafted and sold for profit

## Selling
- `/sell` opens a chest — close it to sell. `/sell hand`, `/sell all`
- DonutSMP-style prices: sugar cane $6, rotten flesh $5, bones $5, blaze rods $40, ender pearls $35
- Renamed items are never sold

## Spawners
- Not sold in the shop: get them from dungeons (Silk Touch) or chat-game/admin prizes
- Stack by right-clicking a spawner with the same type (crouch = whole stack), up to 1,000
- Stacked spawners make loot into storage every 30s (player within 128 blocks) instead of spawning mobs
- Right-click a spawner: take items, **SELL ALL**, or take everything
- Only the owner + teammates can use/break it; explosion-proof
- Mine with a Silk Touch pickaxe (must be empty first) — you get the whole stack back
- Spawn eggs can't change spawners
- Admin: `/servercore spawner <player> <mob> [amount]`

## Auction House — `/ah`
- `/ah sell <price>`, `/ah mine` (click to cancel), `/ah claim`
- 48h listings, 5% tax, 5 listings (more with `servercore.auction.limit.<n>`), confirm before buying, offline sellers get paid

## Teleporting
- Homes: `/sethome`, `/home`, `/homes`, `/delhome` — max 3 (more with `servercore.homes.<n>`)
- `/tpa`, `/tpahere`, `/tpaccept`, `/tpdeny` with clickable buttons
- `/rtp` (`/wild`): random safe spot 500–5,000 blocks out, 10 second cooldown
- 3 second warmup that cancels if you move

## Teams — `/team`
create, invite, join, leave, kick, promote, demote, transfer, info, list, chat, sethome, home, pvp, color, rename, disband. Max 8 members. Tags in chat, tab list and scoreboard.

## PvP
- **Combat tag:** 15s after a hit, actionbar timer, logging out = death, blocks /home /tpa /rtp /team home /shop /sell /ah /vanish
- **Bounties:** `/bounty set <player> <amount>` (min $100), killer collects (not teammates), `/bounty list`, `/bounty check`

## Chat games
Every 15 minutes (2+ players online) a question pops up in chat: math, unscramble or Minecraft trivia. First right answer wins.
- Easy: $500, 16 golden carrots, 4 pearls or 16 iron
- Medium: $2,500, 5 diamonds, 3 golden apples or 32 XP bottles
- Hard: $10,000, a totem, an enchanted golden apple or a netherite ingot
- Admin: `/chatgame start [easy|medium|hard]`, `/chatgame stop`

## Leaderboards — `/lb`
Money, Kills, Deaths, Playtime, Blocks Mined, Blocks Placed, Mobs Killed, Money Made Selling, Money Spent — top 10 + your rank.

## Display
- **Scoreboard:** TwinksSMP title, balance, kills, deaths, team, bounty, auctions, online. `/sb` to hide.
- **Tab list:** TwinksSMP header, online, ping, TPS, balance. Every team gets its own color.

## Chat
- Filter: swears → `****`, slurs blocked + staff alerted, 1.5s cooldown, no repeats, caps lowered
- `/rules` — the 14 server rules · `/help` — TwinksSMP command list

## Staff (ops)
- `/vanish`, `/freeze <player>`, `/invsee <player> [ender]`
- Command blocker hides /seed, /plugins, /version, /tps, /list, `bukkit:` commands etc. from players
- `/servercore reload`

## Permissions
Everyone: shop, sell, auction, balance, pay, baltop, sidebar, home, team, tpa, rtp, bounty, rules, leaderboard, spawner mining.
Ops only: `servercore.eco`, `servercore.admin`, `servercore.vanish`, `servercore.vanish.see`, `servercore.freeze`, `servercore.invsee`, `servercore.invsee.modify`, `servercore.bounty.admin`, `servercore.spawner.admin`, `servercore.chatfilter.bypass`, `servercore.commandblock.bypass`, `servercore.teleport.bypassdelay`, `servercore.rtp.bypasscooldown`.
Extra limits: `servercore.homes.<n>`, `servercore.auction.limit.<n>`.

## Files (in `plugins/ServerCore/`)
- `config.yml` — every message, timer, limit, scoreboard, tab list, filter words, rules, spawner loot
- `shop.yml` — items and prices
- Data (auto-saved): `balances.yml`, `auctions.yml`, `homes.yml`, `teams.yml`, `bounties.yml`, `stats.yml`, `spawners.yml`
