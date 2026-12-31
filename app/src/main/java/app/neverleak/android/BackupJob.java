package app.neverleak.android;

import android.app.job.*;

public final class BackupJob extends JobService {
  @Override
  public boolean onStartJob(JobParameters p) {
    new Thread(() -> jobFinished(p, !Vault.auto(getApplicationContext(), false)), "IslandBackup")
        .start();
    return true;
  }

  @Override
  public boolean onStopJob(JobParameters p) {
    return true;
  }
}
