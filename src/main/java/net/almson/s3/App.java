package net.almson.s3;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Slf4j
public class App {
    public static void main(String... args) {
        log.info("Application starts");

        Handler handler = new Handler();
        handler.sendRequest();

        log.info("Application ends");
    }
}
