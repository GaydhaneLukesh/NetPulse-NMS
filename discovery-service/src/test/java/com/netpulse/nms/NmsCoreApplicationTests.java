package com.netpulse.nms;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Disabled;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Disabled("Requires running external dependencies (PostgreSQL, Kafka, Redis)")
class NmsCoreApplicationTests {

	@Test
	void contextLoads() {
	}

}
