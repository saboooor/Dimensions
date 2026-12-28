# Force Link Addon

An administrative utility addon for the **Dimensions** plugin that allows administrators to manually link two portals together.

## Command Usage
- `/dim forceLink select` (while looking at a portal) - Selects the first portal.
- `/dim forceLink set` (while looking at a second portal) - Links the second portal with the selected one.
- `/dim forceLink cancel` - Clears your pending selection from anywhere and leaves existing links intact.
- `/dim forceLink unlink` - Removes the local link of the portal you are looking at and its matching return link. Both portals stay built.

All actions require `dimensions.command.forceLink`. A selection also clears when you log out or the selected portal breaks.
