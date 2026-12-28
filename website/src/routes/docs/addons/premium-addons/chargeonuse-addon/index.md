---
title: Charge on use
date_created: 11-01-2022
last_updated: 12-28-2026
description: Require an in-game Vault payment to use an entrance
---

# Charge on use

Install Vault and a compatible economy provider on the server. Place the ChargeOnUse JAR in `plugins/Dimensions/Addons` and restart. Check `/dim addons charge` before relying on a fee. The add-on cannot load without Vault.

Add the following settings to your portal file, merging them into any existing `Addon` section.

```yaml
Addon:
  ChargeOnUse:
    Amount: 8
    OneTimePayment: true
    ChargeOnReturn: false
    DenyMessage: "&cUnable to pay the portal fee."
    ChargeMessage: "&aYou paid 8 to use this portal."
```

- Use a finite, positive number for the fee. Zero or an omitted amount disables charging.
- By default each player pays once per built entrance. Set `OneTimePayment` to `false` to charge for each use.
- By default travel from the portal's destination world is free. Set `ChargeOnReturn` to `true` to apply the fee there too. Only players pay.

With the add-on active, a missing economy service, insufficient balance or rejected withdrawal cancels the use. Dimensions reserves the fee before travel and confirms it after success. An accepted command-only use or outgoing proxy request counts at handoff.

A failed local trip, late cancellation or add-on shutdown triggers a refund through the original provider. Check the server log for failed refunds, which include the player UUID and amount for manual reconciliation. Pending charges are held in memory, so check provider records after a crash.
