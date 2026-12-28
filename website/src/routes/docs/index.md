---
title: Get Started
date_created: 07-26-2022
last_updated: 12-28-2026
description: Install Dimensions and create your first portal
---

# Get Started

## Install Dimensions

This build targets Java 21, the Paper 1.21 API and PacketEvents 2.12.0. PacketEvents is a required plugin and must be installed separately.

1. Stop the server. If you are upgrading, back up the server and its `plugins/Dimensions/` folder.
2. Put PacketEvents and the Dimensions plugin JAR in `plugins/`. Keep one copy of each. In the installation ZIP, the main JAR is under `server/plugins/`.
3. To use an [add-on](/docs/addons/what-are-addons/), check its dependencies and copy its JAR from `optional/Addons/` to `plugins/Dimensions/Addons/`. The capital A matters on case-sensitive filesystems. Install [proxy plugins](/docs/addons/premium-addons/proxy-addon/) on the proxy.
4. Start the server. Check the console for missing dependencies and use [`/dim addons`](/docs/general-info/commands/#check-active-add-ons) to see which extensions enabled. Restart the server whenever you change JARs.

When `plugins/Dimensions/Portals/` is empty, Dimensions adds two disabled examples, `aether.yml` and `twilight_forest.yml`. Their destination names are examples too. Choose a [loaded world](/docs/general-info/worlds-dimensions/) on your server before enabling either file.

## Create a portal

1. Open the [portal editor](/editor/). Start a new design or choose **Open file** and select a copy of an example.
2. Enter a unique **Portal ID**. In **Design**, choose a frame, an inner block and dimensions.
3. In **Settings**, select **Enable Portal on Server** and enter a loaded destination world in **Target Dimension**. Note the **Lighter Item**.
4. Choose **Download** and place the resulting `.yml` file in `plugins/Dimensions/Portals/`. Back up any file you plan to replace.
5. Run `/dim reload` and check the enabled and skipped counts. Build the frame in an allowed world, leaving the inside empty, and use the lighter on the frame.

For a concrete first build, follow [the glowstone example](/docs/general-info/how-does-it-work/). See [Editing the portal](/docs/portal-creator/editing-the-portal/) for the design tools and [Downloading the file](/docs/portal-creator/downloading-the-file/) for backups and installation.
