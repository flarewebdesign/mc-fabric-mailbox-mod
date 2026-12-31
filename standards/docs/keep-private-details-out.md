---
name: docs-keep-private-details-out
description: Use when writing a guide, a code comment, a commit message or an issue from notes taken on a real server or a personal machine.
---

# Keep private details out

Nothing in the repository describes a particular person's server, machine or accounts. Guides are written for any server, and a detail from one real setup tells strangers about it.

Leave out:

- Names of people, players, servers and machines.
- Home folder paths, IP addresses and server addresses.
- The mod list, world or backup of a specific server.
- Account names, email addresses, tokens and keys.

Describe the general case. When an example needs a name, use an obvious placeholder such as `Alex` or `example.com`.

## Bad

```markdown
Restored the backup of Alex's survival server to D:\servers\restore and checked
all 4,120 files. With its nine mods plus Fabric Mail, the copy completed 12
start and stop cycles.
```

It records one person's server, folder layout and mod list.

## Good

```markdown
Before upgrading a live server, restore its backup to a separate machine and
confirm that the restored server starts, saves and stops.
```

## Check

Review. Before committing, search the change for your user name, your drive paths and your server's address.
