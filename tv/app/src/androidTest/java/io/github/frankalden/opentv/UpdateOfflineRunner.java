package io.github.frankalden.opentv;
import android.os.Bundle;
import androidx.test.runner.AndroidJUnitRunner;
/** Instrumentation must never call the release API; individual tests can inject a synthetic release. */
public final class UpdateOfflineRunner extends AndroidJUnitRunner {
    @Override public void onCreate(Bundle b){ReleaseUpdate.feed=()->"[]";super.onCreate(b);}
}