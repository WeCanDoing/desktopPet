module org.example.demo {
    requires javafx.controls;   // JavaFX UI
    requires java.logging;      // 操作日志
    requires java.desktop;      // 系统托盘（隐藏/显示宠物）
    requires com.google.gson;   // JSON 配置

    // Gson 反射读写配置 POJO
    opens org.example.demo.config to com.google.gson;

    exports org.example.demo;
}