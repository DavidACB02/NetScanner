package com.netscanner;

import com.netscanner.controller.MainController;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

public class MainApp extends Application {

    public static final String VERSION = "1.0.0";

    @Override
    public void start(Stage primaryStage) throws Exception {
        MainController controller = new MainController(primaryStage);
        Scene scene = controller.buildScene();

        primaryStage.setTitle("NetScanner v" + VERSION);
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(1100);
        primaryStage.setMinHeight(700);
        primaryStage.show();

        controller.initialize();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
