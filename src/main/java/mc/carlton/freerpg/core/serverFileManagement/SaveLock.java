package mc.carlton.freerpg.core.serverFileManagement;

/**
 * One lock for every write of FreeRPG's data files. The timed save, {@code /frpg save}, the save on
 * logout and the save on shutdown run on different threads; without the lock two of them could
 * write the same file at the same moment and leave it half written.
 */
public final class SaveLock {

  public static final Object LOCK = new Object();

  private SaveLock() {
  }
}
