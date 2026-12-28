<img src="images/banner.png" alt="Player Claims: claim land by its corners">

# Player Claims

A Minecraft Java plugin for Paper servers. Players claim land by clicking two corners, and nobody else can break, build or open chests there unless they're trusted.

It works on its own, and works together with [Player Homes](https://github.com/xCh4rL0ttEx/Player-Homes) and [Player Teams](https://github.com/xCh4rL0ttEx/Player-Teams) if you have those too. Players don't need to install anything.

## What it does

- Right-click two corners with a golden shovel and everything between them is yours, from the bottom of the world to the top
- Right-click a corner of your claim, then a new spot, to resize it
- `/claim around` claims a square around you, if you'd rather not pick corners
- Stops other people breaking, building, opening chests, using doors and hurting animals
- Stops creepers, TNT, fire, endermen, and pistons, hoppers, water or lava reaching in from outside
- Trust friends with just doors, with furnaces, with chests and animals too, or with everything
- `/claims` opens a menu with all your claims, who's trusted, and switches for PvP, explosions, fire, mob damage, monsters and visitors
- Shows the edges of a claim in white dots that only you can see
- Says whose claim it is when you walk in or out
- Limits on how many claims and how many blocks each player can have
- Claims are saved after every change, with a backup of the save before

<img src="images/chat.png" alt="Claiming land, trusting a friend and setting a home in chat">

This is a drawn preview with made-up players, so it may look slightly different in the game.

## With Player Homes

With [Player Homes](https://github.com/xCh4rL0ttEx/Player-Homes) 0.2.0 or newer:

- Setting a home on land nobody has claimed offers to claim it for you
- You can't set a home in someone else's claim unless they trust you
- If they stop trusting you, your home there stops working
- `/homes` shows which homes are protected
- `/claim home` takes you to the home in your claim

## With Player Teams

With [Player Teams](https://github.com/xCh4rL0ttEx/Player-Teams) installed:

- Your teammates can use doors, crafting tables, anvils, furnaces and brewing stands in your claims, without trusting each of them
- `/claim team <level>`, or the banner in the claim's menu, gives them more or less. `/claim team none` keeps a claim private
- They lose it as soon as they leave the team or get kicked
- `team` under `new-claims` in the config changes what new claims start with

Anyone you've trusted by name keeps whatever you gave them.

## Installing

You need a [Paper](https://papermc.io) 26.3 server with Java 25.

1. Download the `.jar` from [Releases](https://github.com/xCh4rL0ttEx/Player-Claims/releases)
2. Put it in your server's `plugins` folder
3. Restart the server
4. Edit `plugins/PlayerClaims/config.yml`, then run `/claims reload`

This is an early version, so try it with a second account before relying on it, and keep backups of your world.

## Commands

| Command | What it does | Who can use it |
|---|---|---|
| `/claim` | Says whose land you're on and shows its edges | Everyone |
| `/claim corner` | Uses where you're standing as a corner | Everyone |
| `/claim around [size]` | Claims a square around you | Everyone |
| `/claim cancel` | Forgets the corner you picked | Everyone |
| `/claim trust <player> [use\|work\|chests\|build]` | Trusts someone in the claim you're in | Everyone |
| `/claim untrust <player>` | Stops trusting them | Everyone |
| `/claim team <none\|use\|work\|chests\|build>` | Chooses what your team can use in the claim you're in (needs Player Teams) | Everyone |
| `/claim name <name>` | Renames the claim you're in | Everyone |
| `/claim show` | Shows its edges | Everyone |
| `/claim home [claim]` | Goes to the home in your claim (needs Player Homes) | Everyone |
| `/unclaim` | Removes the claim you're in, once you type it twice | Everyone |
| `/claims` | Opens your claims menu | Everyone |
| `/claims <player>` | Opens someone else's claims | Operators |
| `/claim bypass` | Lets you build and change things in anyone's claim until you type it again | Operators |
| `/claims reload` | Reloads the config | Operators |

## Trust

| Level | What they can do |
|---|---|
| `use` | Doors, gates, buttons, levers, beds and boats |
| `work` | The same, plus anvils, furnaces, smokers and brewing stands |
| `chests` | The same, plus chests, barrels, animals and villagers |
| `build` | Everything, including breaking and building |

Anyone can use crafting tables, as nothing in the claim changes. Someone who can use a furnace can take what's in it too.

It's `build` if you don't say. Only the owner can trust people, change the switches or remove the claim.

## Permissions

| Permission | What it's for | Default |
|---|---|---|
| `claims.use` | Claim land and manage your own claims | Everyone |
| `claims.limit.<number>` | Lets a player have that many claims | Nobody |
| `claims.blocks.<number>` | Lets a player's claims cover that many blocks | Nobody |
| `claims.unlimited` | As much land as you like | Operators |
| `claims.admin` | Everyone's claims, `/claim bypass` and `/claims reload` | Operators |

## Config

Everything is in `config.yml`: the tool, the limits (5 claims and 2,500 blocks each by default), the smallest a claim can be, what's allowed in new claims, worlds nobody can claim in, and every message. Messages use colours like `<gray>`, `<white>` or `<#9ca3af>`.

Claims are kept in `plugins/PlayerClaims/claims.yml`, with the save before in `claims-backup.yml`.

## Building it

You need Java 25.

```
./gradlew build
```

The `.jar` will be in `build/libs`. GitHub also builds it after every change, and you can download it from the Actions tab.

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

See [LICENSE](LICENSE) for what you can do with the code.
