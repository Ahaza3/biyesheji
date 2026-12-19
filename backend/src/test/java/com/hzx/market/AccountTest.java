package com.hzx.market;

import com.hzx.market.common.Api.Failure;
import com.hzx.market.service.AccountService;
import com.hzx.market.service.AccountService.Login;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="DB_URL", matches="jdbc:mysql://localhost:3306/campus_market_test_[0-9]+.*")
@Transactional
class AccountTest {
    @Autowired AccountService accounts;
    @Autowired JdbcTemplate db;

    @Test void registrationAndVerification() {
        var input=new Login("test-"+UUID.randomUUID(),"testing-123");
        accounts.register(input);
        long uid=accounts.authenticate(input);
        assertEquals("USER",accounts.profile(uid).get("role"));
        assertEquals(false,accounts.profile(uid).get("verified"));
        assertThrows(Failure.class,()->accounts.register(input));
        assertThrows(Failure.class,()->accounts.authenticate(new Login(input.username(),"incorrect")));
        assertThrows(Failure.class,()->accounts.verify(uid,"DEMO001","林夏"));
        String no=UUID.randomUUID().toString().replace("-","");
        db.update("INSERT INTO campus_student(student_no,real_name) VALUES(?,'demo')",no);
        accounts.verify(uid,no,"demo");
        assertThrows(Failure.class,()->accounts.edit(uid,Map.of("role","ADMIN")));
        accounts.edit(uid,Map.of("nickname","Test"));
        var profile=accounts.publicProfile(uid);
        assertEquals(true,profile.get("verified"));
        assertEquals("Test",profile.get("nickname"));
        assertFalse(profile.containsKey("username"));
        assertFalse(profile.containsKey("realName"));
        assertFalse(profile.containsKey("studentNo"));
    }
}
