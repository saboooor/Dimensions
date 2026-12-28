package me.xxastaspastaxx.dimensions.customportal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.function.Consumer;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Keeps a loaded definition associated with its actual .yml or .yaml file. */
public final class PortalConfiguration extends YamlConfiguration {
  private final Path source;

  PortalConfiguration(Path file) throws IOException, InvalidConfigurationException {
    source = file.toRealPath();
    load(source.toFile());
  }

  /** Edit the latest file, preserving other commands' changes and edits made since reload. */
  public static void update(YamlConfiguration config, Consumer<YamlConfiguration> edit)
      throws IOException, InvalidConfigurationException {
    if (!(config instanceof PortalConfiguration loaded))
      throw new IOException("Portal has no source file");
    synchronized (loaded) {
      var next = new PortalConfiguration(loaded.source);
      edit.accept(next);
      String yaml = next.saveToString();
      next.write(yaml);
      loaded.loadFromString(yaml);
    }
  }

  void saveMigration() throws IOException {
    write(saveToString());
  }

  private void write(String yaml) throws IOException {
    Path temp = Files.createTempFile(source.getParent(), ".portal-", ".tmp");
    try {
      Files.writeString(temp, yaml);
      if (Files.getFileAttributeView(source, PosixFileAttributeView.class) != null)
        Files.setPosixFilePermissions(temp, Files.getPosixFilePermissions(source));
      Files.move(temp, source, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temp);
    }
  }
}
