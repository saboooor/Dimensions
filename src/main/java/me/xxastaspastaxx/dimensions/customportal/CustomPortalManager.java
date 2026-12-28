package me.xxastaspastaxx.dimensions.customportal;

import java.util.ArrayList;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.settings.Oogabooga;

/** Manages all custom portals */
public class CustomPortalManager {

  Dimensions pl;
  private CustomPortalLoader.LoadReport loadReport;

  ArrayList<CustomPortal> customPortals = new ArrayList<CustomPortal>();

  /**
   * Constructor of the manager
   *
   * @param pl
   */
  public CustomPortalManager(Dimensions pl) {
    this.pl = pl;

    customPortals.addAll(readDefinitions());
  }

  private ArrayList<CustomPortal> readDefinitions() {
    var loader = new CustomPortalLoader();
    var definitions = loader.loadAll();
    loadReport = loader.getReport();
    return definitions;
  }

  /** Results of the most recent portal definition load. */
  public CustomPortalLoader.LoadReport getLoadReport() {
    return loadReport;
  }

  /**
   * Get all the custom portals registered
   *
   * @return
   */
  public ArrayList<CustomPortal> getCustomPortals() {
    return customPortals;
  }

  /**
   * Get a custom portal by name
   *
   * @param name the name of the portal
   * @return
   */
  public CustomPortal getCustomPortal(String name) {
    for (CustomPortal portal : customPortals) {
      if (portal.getPortalId().contentEquals(name)) return portal;
    }
    return null;
  }

  /** Reload all custom portals */
  public void reload() {
    ArrayList<CustomPortal> loaded = readDefinitions();
    customPortals.clear();
    if (Oogabooga.oogabooga() && loaded.size() > 2) {
      me.xxastaspastaxx.dimensions.DimensionsDebbuger.VERY_LOW.print(
          Oogabooga.boogaooga() + ": Limiting custom portal configs to 2.");
      customPortals.addAll(loaded.subList(0, 2));
    } else {
      customPortals.addAll(loaded);
    }
  }
}
