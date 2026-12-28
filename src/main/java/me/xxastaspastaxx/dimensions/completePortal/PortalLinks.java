package me.xxastaspastaxx.dimensions.completePortal;

/** Coordinates reciprocal links between portals that may be owned by different regions. */
public final class PortalLinks {
  // Keep the critical section limited to link state. Never dispatch events or edit blocks here.
  static final Object LOCK = new Object();

  private PortalLinks() {}

  /** Complete a pair if neither end has a different partner. */
  public static boolean connect(CompletePortal first, CompletePortal second) {
    synchronized (LOCK) {
      if (!canPair(first, second)) return false;
      CompletePortal a = first.getLinkedPortal(), b = second.getLinkedPortal();
      if ((a != null && a != second) || (b != null && b != first)) return false;
      if (a == null) first.setLinkedPortal(second);
      if (b == null) second.setLinkedPortal(first);
      return true;
    }
  }

  /** Explicitly replace both links, leaving unrelated one-way destinations alone. */
  public static boolean replace(CompletePortal first, CompletePortal second) {
    synchronized (LOCK) {
      if (!canPair(first, second)) return false;
      disconnect(first);
      disconnect(second);
      return connect(first, second);
    }
  }

  /** After checking both endpoints, only replace the partners the caller inspected. */
  public static boolean replaceIfUnchanged(
      CompletePortal first,
      CompletePortal second,
      CompletePortal firstPeer,
      CompletePortal secondPeer) {
    synchronized (LOCK) {
      return canPair(first, second)
          && first.getLinkedPortal() == firstPeer
          && second.getLinkedPortal() == secondPeer
          && replace(first, second);
    }
  }

  /** Remove only the inspected local link, never a new partner or a proxy self-link. */
  public static boolean disconnectIfLinked(CompletePortal portal, CompletePortal expected) {
    synchronized (LOCK) {
      return canPair(portal, expected)
          && portal.getLinkedPortal() == expected
          && disconnect(portal);
    }
  }

  private static boolean canPair(CompletePortal a, CompletePortal b) {
    return a != null && b != null && a != b && !a.brokenPortal && !b.brokenPortal;
  }

  /** Remove this link and the return link only if it still points back. */
  public static boolean disconnect(CompletePortal portal) {
    synchronized (LOCK) {
      CompletePortal peer = portal.getLinkedPortal();
      if (peer == null) return false;
      portal.unlinkPortal();
      if (peer != portal && peer.getLinkedPortal() == portal) peer.unlinkPortal();
      return true;
    }
  }

  static void finishRestore(CompletePortal restored, CompletePortal peer) {
    synchronized (LOCK) {
      if (restored.getLinkedPortal() == peer && !connect(restored, peer)) restored.unlinkPortal();
    }
  }

  static void retire(CompletePortal portal) {
    synchronized (LOCK) {
      portal.brokenPortal = true;
      disconnect(portal);
    }
  }
}
