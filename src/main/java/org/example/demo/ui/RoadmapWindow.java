package org.example.demo.ui;

import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import org.example.demo.DesktopPetApp;
import org.example.demo.util.AppLogger;

/**
 * 职责：进化路线图查看窗口。展示 resources/roadmap/evolution_roadmap.png
 * （残渣卵 → 灰牙 → 噬数兽 → 断章使 → 虚空回收站之主），并标注当前所处阶段。
 *
 * 注意：图片缺失时给出文字提示而不是抛异常；窗口可滚动查看大图。
 */
public class RoadmapWindow {

    private final Stage stage = new Stage();

    public RoadmapWindow(DesktopPetApp app) {
        BorderPane root = new BorderPane();
        var url = RoadmapWindow.class.getResource("/roadmap/evolution_roadmap.png");
        if (url != null) {
            ImageView view = new ImageView(new Image(url.toExternalForm()));
            view.setPreserveRatio(true);
            view.setFitWidth(1100);
            view.setSmooth(true);
            ScrollPane scroll = new ScrollPane(view);
            scroll.setPannable(true);
            root.setCenter(scroll);
        } else {
            AppLogger.warn("路线图缺失: /roadmap/evolution_roadmap.png", null);
            root.setCenter(new Label("路线图文件缺失：src/main/resources/roadmap/evolution_roadmap.png"));
        }
        Label footer = new Label("当前种族：" + app.config().raceForLevel(app.data().getLevel()).getRaceName()
                + "（" + app.config().getNickname() + " Lv." + app.data().getLevel() + "）  路线："
                + app.config().getRaces().stream()
                        .map(org.example.demo.config.Race::getRaceName)
                        .collect(java.util.stream.Collectors.joining(" → ")));
        footer.getStyleClass().add("hell-stats");
        footer.setStyle("-fx-padding: 8;");
        root.setBottom(footer);

        stage.setTitle("进化路线图");
        stage.initOwner(app.petStage());
        Scene scene = new Scene(Theme.withBackground(root, app.config()), 1140, 640);
        Theme.apply(scene);
        stage.setScene(scene);
    }

    public void show() {
        stage.show();
        stage.toFront();
    }
}