package com.netpulse.nms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class NmsCoreApplication {

	public static void main(String[] args) {
		SpringApplication.run(NmsCoreApplication.class, args);
	}

}
