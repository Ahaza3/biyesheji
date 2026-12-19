package com.hzx.market;

import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class CampusMarketApplicationTests {
    @Test
    void loadsMyBatis(@Autowired SqlSessionFactory factory) {
        assertNotNull(factory.getConfiguration().getEnvironment().getDataSource());
    }
}
