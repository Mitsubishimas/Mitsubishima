package com.mitsubishima.scanner;

import android.app.Application;

public class MainApplication extends Application {
    private ELM327Connection connection;
    
    public ELM327Connection getConnection() {
        return connection;
    }
    
    public void setConnection(ELM327Connection connection) {
        this.connection = connection;
    }
}
