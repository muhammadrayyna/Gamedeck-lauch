package app.gamedeck;

import android.app.Application;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        I18n.init(this);
    }
}
