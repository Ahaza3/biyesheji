package com.hzx.market;

import com.hzx.market.common.Api.Failure;
import com.hzx.market.service.TradeService;
import com.hzx.market.service.TradeService.*;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named="DB_URL",matches="jdbc:mysql://localhost:3306/campus_market_test_[0-9]+.*")
class BoundaryTest {
    @Autowired TradeService trade;
    @Autowired JdbcTemplate db;
    @Autowired org.apache.ibatis.session.SqlSession sql;
    long pid,slot;

    // Only this transaction's MySQL connection observes the simulated time.
    void at(String time) {
        long seconds=LocalDateTime.parse("2030-01-"+time).toEpochSecond(java.time.ZoneOffset.ofHours(8));
        db.execute("SET SESSION timestamp="+seconds);
        sql.clearCache();
    }

    @BeforeEach void setup() {
        at("01T16:00");
        db.update("""
          INSERT INTO product(seller_id,category_id,title,description,price,area,condition_code,published_at)
          VALUES(1,2,'book','sample',30,'A','new',NOW(3))
          """);
        pid=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        db.update("INSERT INTO meetup_slot(product_id,start_at,end_at,place) VALUES(?,'2030-01-01 18:00','2030-01-01 19:00','A')",pid);
        slot=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
    }

    @AfterEach void restore(){db.execute("SET SESSION timestamp=DEFAULT");}

    long book(int version) {
        var response=(Map<?,?>)trade.book(2,new Booking(pid,slot,version,UUID.randomUUID().toString()));
        return Long.parseLong(response.get("orderId").toString());
    }

    @ParameterizedTest @ValueSource(strings={"01T18:00:00","01T18:00:01"})
    void cutoff(String time) {
        at(time);
        assertThrows(Failure.class,()->book(1));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM trade_order WHERE product_id=?",Integer.class,pid));
    }

    @Test void startedSlotCannotBeReused() {
        at("01T17:59:59");
        long id=book(1);
        at("01T18:10");
        trade.act(2,id,"cancel",new Action("late",null,null));
        assertThrows(Failure.class,()->book(3));
    }

    @Autowired com.hzx.market.service.CommunityService community;
    @Autowired com.hzx.market.mapper.CommunityMapper reviews;
    @Autowired com.hzx.market.mapper.AccountMapper accounts;

    @Test void visibilityChangesExactlyAtDeadlineBeforeNotification(){
        long id=book(1);
        trade.act(1,id,"confirm",null);
        trade.act(2,id,"confirm",null);
        var review=new com.hzx.market.service.CommunityService.Review(4,List.of("tag"),"private until deadline");
        community.review(2,id,review);
        at("08T15:59:59");
        var before=trade.detail(1,id);
        assertNull(before.get("receivedBody"));
        assertNull(before.get("receivedStars"));
        assertNull(before.get("receivedTags"));
        assertNull(before.get("myReviewId"));
        assertNotNull(trade.detail(2,id).get("myReviewId"));
        assertFalse(community.reviewPage(1,null,1).toString().contains("private until deadline"));
        assertNotNull(trade.detail(2,id).get("reviewSubmittedAt"));
        assertEquals(List.of("REVIEW"),before.get("allowedActions"));
        long prior=((Number)accounts.credit(1,"SELLER").get("count")).longValue();
        at("08T16:00");
        var after=trade.detail(1,id);
        assertEquals("private until deadline",after.get("receivedBody"));
        assertTrue(community.reviewPage(1,null,1).toString().contains("private until deadline"));
        assertEquals(List.of("REPORT_REVIEW"),after.get("allowedActions"));
        assertEquals(prior+1,((Number)accounts.credit(1,"SELLER").get("count")).longValue());
        assertTrue(reviews.reviews(1,"SELLER",0).stream().anyMatch(r->"private until deadline".equals(r.get("body"))));
        assertThrows(Failure.class,()->community.review(1,id,review));
        at("08T16:01");
        community.publishDue(id);
        community.publishDue(id);
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM notification WHERE event_key=?",Integer.class,"PUBLIC:"+id));
        assertEquals(0,db.queryForObject("SELECT TIMESTAMPDIFF(SECOND,completed_at+INTERVAL 7 DAY,published_at) FROM trade_order o JOIN review r ON r.order_id=o.id WHERE o.id=?",Integer.class,id));
    }

    @Test void twoHours() {
        long id=book(1);
        at("01T20:59:59");
        trade.expire(id);
        assertEquals("WAITING",trade.detail(2,id).get("status"));
        at("01T21:00");
        trade.expire(id);
        assertEquals("CANCELLED",trade.detail(2,id).get("status"));
    }

    @ParameterizedTest @ValueSource(strings={"17","20"})
    void laterOfFirstConfirmationAndEnd(String hour) {
        long id=book(1);
        at("01T"+hour+":00");
        trade.act(1,id,"confirm",null);
        String due=hour.equals("17")?"19":"20";
        at("02T"+(Integer.parseInt(due)-1)+":59:59");
        trade.expire(id);
        assertEquals("ONE_CONFIRMED",trade.detail(2,id).get("status"));
        at("02T"+due+":00");
        trade.expire(id);
        assertEquals("DISPUTED",trade.detail(2,id).get("status"));
        assertEquals("TIMEOUT",trade.detail(2,id).get("triggerType"));
    }
}
