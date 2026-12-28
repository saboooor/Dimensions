---
title: Get Started
date_created: 07-26-2022
last_updated: 12-27-2026
description: Install Dimensions and create your first portal
---

# Get Started

## Install Dimensions

Put the Dimensions plugin JAR in your server’s `plugins` folder and restart the server.
On the first run, an empty `plugins/Dimensions/Portals` folder receives two disabled examples, `aether.yml` and `twilight_forest.yml`.

## Create a portal

1. Open the [portal editor](/editor/). Start a new design or choose **Open file** and select a copy of an example.
2. Enter a unique **Portal ID**. In **Design**, choose a frame, an inner block and dimensions.
3. In **Settings**, select **Enable Portal on Server** and enter a loaded destination world in **Target Dimension**. Note the **Lighter Item**.
4. Choose **Download** and place the resulting `.yml` file in `plugins/Dimensions/Portals/`. Back up any file you plan to replace.
5. Run `/dim reload` and check the enabled and skipped counts. Build the frame in an allowed world, leaving the inside empty, and use the lighter on the frame.

See [Editing the portal](/docs/portal-creator/editing-the-portal/) for the design tools and [Downloading the file](/docs/portal-creator/downloading-the-file/) for backups and installation.
