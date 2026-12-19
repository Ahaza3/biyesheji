package com.hzx.market;

import com.hzx.market.common.Api.Failure;
import com.hzx.market.service.TradeService;
import com.hzx.market.service.TradeService.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="DB_URL", matches="jdbc:mysql://localhost:3306/campus_market_test_[0-9]+.*")
class TradeTest {
    @Autowired TradeService service;
    @Autowired JdbcTemplate db;

    long fixture() {
        db.update("""
             INSERT INTO product(seller_id,category_id,title,description,price,area,condition_code,published_at)
             VALUES(1,2,'test book','snapshot',30,'A','new',NOW(3))
             """);
        long id=db.queryForObject("SELECT MAX(id) FROM product",Long.class);
        for(int i=1;i<=2;i++) db.update("""
            INSERT INTO meetup_slot(product_id,start_at,end_at,place)
            VALUES(?,NOW()+INTERVAL ? DAY,NOW()+INTERVAL ? DAY +INTERVAL 1 HOUR,'A')
            """,id,i,i);
        return id;
    }

    Booking booking(long pid,int n) {
        long sid=db.queryForList("SELECT id FROM meetup_slot WHERE product_id=? ORDER BY id",Long.class,pid).get(n);
        int version=db.queryForObject("SELECT version FROM product WHERE id=?",Integer.class,pid);
        return new Booking(pid,sid,version,UUID.randomUUID().toString());
    }

    long book(long user,Booking booking) {
        return Long.parseLong((String)((Map<?,?>)service.book(user,booking)).get("orderId"));
    }

    @Test void twoBuyersAndReplay() throws Exception {
        long pid=fixture();
        Booking[] attempts={booking(pid,0),booking(pid,1)};
        var start=new CyclicBarrier(2);
        var pool=Executors.newFixedThreadPool(2);
        try {
            List<Future<Long>> futures=new ArrayList<>();
            for(int i=0;i<2;i++) {
                int n=i;
                futures.add(pool.submit(()->{
                    start.await(5,TimeUnit.SECONDS);
                    try {return book(n+2,attempts[n]);}
                    catch(Failure rejected){return 0L;}
                }));
            }
            long a=futures.get(0).get(10,TimeUnit.SECONDS), b=futures.get(1).get(10,TimeUnit.SECONDS);
            assertTrue((a>0) != (b>0));
            long winner=a>0?2:3, other=5-winner, id=a+b;
            assertEquals(id,book(winner,attempts[(int)winner-2]));
            assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM trade_order WHERE product_id=?",Integer.class,pid));
            service.send(winner,id,"hello");
            assertThrows(Failure.class,()->service.messages(other,id,0));
            Action action=new Action("cancel",null,null);
            service.act(winner,id,"cancel",action);
            long next=book(other,booking(pid,0));
            service.act(winner,id,"cancel",action);
            assertEquals(next,db.queryForObject("SELECT id FROM trade_order WHERE active_product_id=?",Long.class,pid));
            service.act(1,next,"confirm",null);
            Object first=service.detail(1,next).get("dueAt");
            service.act(1,next,"confirm",null);
            assertEquals(first,service.detail(1,next).get("dueAt"));
            service.act(other,next,"confirm",null);
            service.act(other,next,"confirm",null);
            assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM settlement WHERE order_id=?",Integer.class,next));
            assertEquals("SOLD",db.queryForObject("SELECT trade_status FROM product WHERE id=?",String.class,pid));
        } finally {pool.shutdownNow();}
    }

    @Test void rollbackAndDeadlines() {
        long pid=fixture();
        Booking bad=new Booking(pid,booking(2,0).slotId(),1,"bad-"+pid);
        assertThrows(Failure.class,()->book(2,bad));
        assertEquals("FREE",db.queryForObject("SELECT trade_status FROM product WHERE id=?",String.class,pid));
        long id=book(2,booking(pid,0));
        db.update("UPDATE trade_order SET due_at=NOW() WHERE id=?",id);
        service.expire(id);
        assertEquals("CANCELLED",service.detail(2,id).get("status"));
        long next=book(3,booking(pid,0));
        service.act(3,next,"confirm",null);
        db.update("UPDATE trade_order SET due_at=NOW() WHERE id=?",next);
        service.act(1,next,"confirm",null);
        assertEquals("DISPUTED",service.detail(3,next).get("status"));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM settlement WHERE order_id=?",Integer.class,next));
    }
}
