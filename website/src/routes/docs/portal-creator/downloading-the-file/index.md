---
title: Downloading the file
date_created: 07-26-2022
last_updated: 12-27-2026
description: Save an editable project and install the generated portal YAML
---

# Downloading the file

| Goal | Editor control | Result |
| --- | --- | --- |
| Install a portal on the server | **Download** | A `.yml` file named after the portal ID |
| Inspect or copy the configuration | **Preview YAML** | The current server settings |
| Keep an editable backup | **Save file** | A `.dimensions.json` file with settings, add-on selections and particle layers |
| Include a particle snapshot | **Particles → Download portal and pack (.zip)** | A [linked portal and particle pack](/docs/addons/premium-addons/particles-addon/#particles-editor) |
| Save to your account | **Save**, **Update** or **Copy** | A saved design you can reopen in the editor |

## Install the YAML file

1. Check **Settings → Enable Portal on Server**, the destination world and the lighter item.
2. Download the portal. For the ID `garden_gate`, copy `garden_gate.yml` into `plugins/Dimensions/Portals/`. Keep any backups outside that folder.
3. Run [`/dim reload`](/docs/general-info/commands/#reload-portal-definitions) and check the result. If a file was skipped, the console gives the reason.

The plugin treats the full filename of a legacy `.yaml` file as its ID. For example, opening `gate.yaml` and choosing **Download** produces `gate.yaml.yml`. Both filenames resolve to the same ID. To update the original, back it up and replace its contents. If both files remain in the folder, the plugin keeps `gate.yaml` and skips `gate.yaml.yml`.
