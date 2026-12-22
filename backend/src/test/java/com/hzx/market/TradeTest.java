package com.hzx.market;

import com.hzx.market.common.Api.Failure;
import com.hzx.market.service.TradeService;
import com.hzx.market.service.TradeService.*;
import com.hzx.market.service.CommunityService.Review;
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

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints={0,1})
    void twoBuyersAndReplay(int secondSlot) throws Exception {
        long pid=fixture();
        Booking[] attempts={booking(pid,0),booking(pid,secondSlot)};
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
            var list=(Map<?,?>) service.list(winner,1,10,"BUYER","WAITING");
            var newest=(Map<?,?>)((List<?>)list.get("items")).get(0);
            assertEquals(service.detail(winner,id).get("snapshot"),newest.get("snapshot"));
            assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM trade_order WHERE product_id=?",Integer.class,pid));
            service.send(winner,id,"hello");
            assertThrows(Failure.class,()->service.messages(other,id,0));
            Action action=new Action("cancel",null,null);
            service.act(winner,id,"cancel",action);
            assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM meetup_slot WHERE product_id=? AND removed_at IS NULL",Integer.class,pid));
            long next=book(other,booking(pid,0));
            var original=attempts[(int)winner-2];
            assertEquals(String.valueOf(id),service.lookupBooking(winner,original).get("orderId"));
            assertEquals(id,book(winner,original));
            assertEquals("CANCELLED",service.detail(winner,id).get("status"));
            service.act(winner,id,"cancel",action);
            assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM notification WHERE event_key=?",Integer.class,"ORDER:"+id+":CANCELLED"));
            assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM operation_log WHERE order_id=? AND to_state='CANCELLED'",Integer.class,id));
            System.out.printf("TC08/10 product=%d requestA=%s slotA=%d orderA=%d requestB=%s slotB=%d orderB=%d rebook=%d%n",
                    pid,attempts[0].requestNo(),attempts[0].slotId(),a,attempts[1].requestNo(),attempts[1].slotId(),b,next);
            assertThrows(Failure.class,()->service.send(other,id,"old order"));
            assertThrows(Failure.class,()->service.messages(winner,next,0));
            assertThrows(Failure.class,()->service.send(winner,next,"not mine"));
            assertEquals(next,db.queryForObject("SELECT id FROM trade_order WHERE active_product_id=?",Long.class,pid));
            service.act(1,next,"confirm",null);
            assertThrows(Failure.class,()->service.act(other,next,"cancel",action));
            Object first=service.detail(1,next).get("dueAt");
            service.act(1,next,"confirm",null);
            assertEquals(first,service.detail(1,next).get("dueAt"));
            service.act(other,next,"confirm",null);
            service.act(other,next,"confirm",null);
            assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM settlement WHERE order_id=?",Integer.class,next));
            assertEquals("SOLD",db.queryForObject("SELECT trade_status FROM product WHERE id=?",String.class,pid));
        } finally {pool.shutdownNow();}
    }

    @Test void actorAndStateChecks() {
        long pid=fixture();
        Booking intent=booking(pid,0);
        assertThrows(Failure.class,()->book(1,intent));
        assertThrows(Failure.class,()->book(4,intent));
        assertThrows(Failure.class,()->book(5,intent));
        long id=book(2,intent);
        assertThrows(Failure.class,()->service.act(2,id,"cancel",new Action(" ",null,null)));
        assertThrows(Failure.class,()->service.act(1,id,"cancel",new Action("reason",null,null)));
        assertThrows(Failure.class,()->service.act(2,id,"disputes",new Action("reason",null,null)));
        assertThrows(Failure.class,()->service.messages(5,id,0));
        assertThrows(Failure.class,()->service.takedown(3,pid,2,"forbidden"));
        assertEquals("WAITING",service.detail(2,id).get("status"));
        service.act(1,id,"cancel",new Action("unavailable","RESUME",null));
        assertThrows(Failure.class,()->book(3,booking(pid,0)));
        long other=book(3,booking(pid,1));
        assertNotEquals(id,other);
        service.act(1,other,"cancel",new Action("unavailable","RESUME",null));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM meetup_slot WHERE product_id=? AND removed_at IS NULL",Integer.class,pid));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(longs={1,2})
    void eitherPartyCanDispute(long applicant) {
        long pid=fixture(),id=book(2,booking(pid,0));
        service.act(2,id,"confirm",null);
        Object first=service.detail(2,id).get("buyerConfirmedAt");
        service.act(applicant,id,"disputes",new Action("check handover",null,List.of()));
        service.expire(id);
        assertThrows(Failure.class,()->service.act(1,id,"confirm",null));
        assertEquals("DISPUTED",service.detail(1,id).get("status"));
        assertEquals(first,service.detail(2,id).get("buyerConfirmedAt"));
        assertNull(service.detail(1,id).get("dueAt"));
        assertEquals(applicant,db.queryForObject("SELECT applicant_id FROM dispute WHERE order_id=?",Long.class,id));
        assertEquals("RESERVED",db.queryForObject("SELECT trade_status FROM product WHERE id=?",String.class,pid));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"WAITING","ONE_CONFIRMED","DISPUTED","COMPLETED"})
    void takedownUsesActualConfirmations(String initial) {
        long pid=fixture(),id=book(2,booking(pid,0));
        if(!initial.equals("WAITING")) service.act(2,id,"confirm",null);
        if(initial.equals("COMPLETED")) service.act(1,id,"confirm",null);
        if(initial.equals("DISPUTED")) service.act(1,id,"disputes",new Action("reason",null,null));
        int version=booking(pid,0).version();
        service.takedown(5,pid,version,"removed");
        assertEquals("BLOCKED",db.queryForObject("SELECT audit_status FROM product WHERE id=?",String.class,pid));
        var result=service.detail(2,id);
        switch(initial) {
            case "WAITING" -> {
                assertEquals("CANCELLED",result.get("status"));
                service.act(2,id,"cancel",new Action("again",null,null));
                assertThrows(Failure.class,()->book(3,booking(pid,1)));
            }
            case "COMPLETED" -> assertEquals("COMPLETED",result.get("status"));
            default -> {
                assertEquals("DISPUTED",result.get("status"));
                assertEquals(initial.equals("DISPUTED")?"MANUAL":"TAKEDOWN",result.get("triggerType"));
            }
        }
        assertEquals(initial.equals("COMPLETED")?1:0,db.queryForObject("SELECT COUNT(*) FROM settlement WHERE order_id=?",Integer.class,id));
    }

    @Test void snapshotIsImmutableAcrossCancellationAndResale() {
        long pid=fixture();
        db.update("INSERT INTO product_image(product_id,file_key,sort_no) VALUES(?, 'snapshot-photo.png', 0)",pid);
        long old=book(2,booking(pid,0));
        service.act(1,old,"cancel",new Action("change price","PAUSE",null));
        assertEquals("SELLER",db.queryForObject("SELECT pause_reason FROM product WHERE id=?",String.class,pid));
        assertEquals(booking(pid,1).slotId(),db.queryForObject("SELECT id FROM meetup_slot WHERE product_id=? AND removed_at IS NULL",Long.class,pid));
        assertThrows(Failure.class,()->book(3,booking(pid,1)));
        db.update("UPDATE product SET price=50,description='revised',condition_code='used',pause_reason='NONE',version=version+1 WHERE id=?",pid);
        db.update("UPDATE product_image SET file_key='other.png' WHERE product_id=?",pid);
        long current=book(3,booking(pid,1));
        var original=service.detail(2,old);
        var revised=service.detail(3,current);
        assertEquals("30.00",original.get("agreedPrice"));
        assertEquals("50.00",revised.get("agreedPrice"));
        var snapshot=(com.fasterxml.jackson.databind.JsonNode)original.get("snapshot");
        assertEquals("snapshot",snapshot.path("description").asText());
        assertEquals("new",snapshot.path("conditionCode").asText());
        assertTrue(mapper.snapshotAccess(old,2,"snapshot-photo.png"));
        assertFalse(mapper.snapshotAccess(old,3,"snapshot-photo.png"));
        assertFalse(mapper.snapshotAccess(current,3,"snapshot-photo.png"));
    }

    @Autowired com.hzx.market.mapper.TradeMapper mapper;

    @Autowired com.hzx.market.service.CommunityService community;

    // Separate Spring transactions start together. Only expected domain rejections count as a losing request.
    private List<Boolean> race(Runnable left,Runnable right) throws Exception {
        var gate=new CyclicBarrier(2);
        var pool=Executors.newFixedThreadPool(2);
        try {
            List<Future<Boolean>> attempts=new ArrayList<>();
            for(var action:List.of(left,right)){
                attempts.add(pool.submit(()->{
                    gate.await(5,TimeUnit.SECONDS);
                    try {action.run();return true;}
                    catch(Failure rejected){return false;}
                }));
            }
            return List.of(attempts.get(0).get(10,TimeUnit.SECONDS),attempts.get(1).get(10,TimeUnit.SECONDS));
        } finally {pool.shutdownNow();}
    }

    private int count(String sql,long id){
        return db.queryForObject("SELECT COUNT(*) FROM "+sql,Integer.class,id);
    }

    private void checkTerminal(long id,String status){
        assertEquals(status,service.detail(2,id).get("status"));
        assertEquals("COMPLETED".equals(status)?1:0,count("settlement WHERE order_id=?",id));
        assertEquals(1,count("operation_log WHERE order_id=? AND to_state='"+status+"'",id));
        assertEquals(2,count("notification WHERE event_key=CONCAT('ORDER:',?,':"+status+"')",id));
    }

    @Test void simultaneousRetriesShareOneBooking() throws Exception {
        long pid=fixture();
        var input=booking(pid,0);
        var results=new ConcurrentLinkedQueue<BookingResult>();
        var accepted=race(()->results.add(service.submitBooking(2,input)),()->results.add(service.submitBooking(2,input)));
        assertEquals(List.of(true,true),accepted);
        assertEquals(1,results.stream().filter(BookingResult::created).count());
        var id=service.lookupBooking(2,input).get("orderId");
        assertNotNull(id);
        assertTrue(results.stream().allMatch(result->id.equals(result.order().get("orderId"))));
        assertEquals(1,count("trade_order WHERE product_id=?",pid));
        assertEquals(1,count("operation_log WHERE order_id=? AND to_state='WAITING'",Long.parseLong(id.toString())));
        assertEquals(2,count("notification WHERE event_key=CONCAT('ORDER:',?,':WAITING')",Long.parseLong(id.toString())));
    }

    @Test void simultaneousHandover() throws Exception {
        long id=book(2,booking(fixture(),0));
        assertEquals(List.of(true,true),race(()->service.act(1,id,"confirm",null),()->service.act(2,id,"confirm",null)));
        checkTerminal(id,"COMPLETED");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(longs={1,2})
    void simultaneousReviews(long secondAuthor) throws Exception {
        long id=book(2,booking(fixture(),0));
        service.act(1,id,"confirm",null);
        service.act(2,id,"confirm",null);
        try {
            var accepted=race(()->community.review(2,id,new Review(5,null,"first")),
                    ()->community.review(secondAuthor,id,new Review(4,null,"second")));
            if(secondAuthor==2){
                assertNotEquals(accepted.get(0),accepted.get(1));
                assertEquals(1,count("review WHERE order_id=?",id));
                assertEquals(0,count("notification WHERE event_key=CONCAT('PUBLIC:',?)",id));
                assertNull(service.detail(1,id).get("receivedStars"));
                community.review(1,id,new Review(3,null,null));
            }else assertEquals(List.of(true,true),accepted);
            assertEquals(2,count("review WHERE published_at IS NOT NULL AND order_id=?",id));
            assertEquals(1,count("notification WHERE event_key=CONCAT('INVITE:',?)",id));
            assertEquals(2,count("notification WHERE event_key=CONCAT('PUBLIC:',?)",id));
            for(long uid:new long[]{1,2})
                assertEquals(service.detail(uid,id).get("myReviewId"),service.detail(3-uid,id).get("receivedReviewId"));
        } finally {
            // These committed transactions must not alter the demo users' credit for other tests.
            db.update("DELETE FROM review WHERE order_id=?",id);
        }
    }

    @Test void confirmationAndExpiredOrder() throws Exception {
        long id=book(2,booking(fixture(),0));
        db.update("UPDATE trade_order SET due_at=NOW(3) WHERE id=?",id);
        race(()->service.expire(id),()->service.act(1,id,"confirm",null));
        checkTerminal(id,"CANCELLED");
        assertNull(service.detail(2,id).get("sellerConfirmedAt"));
    }

    @Test void takedownAndFinalConfirmation() throws Exception {
        long pid=fixture(),id=book(2,booking(pid,0));
        service.act(1,id,"confirm",null);
        int version=booking(pid,0).version();
        var accepted=race(()->service.act(2,id,"confirm",null),()->service.takedown(5,pid,version,"violation"));
        assertNotEquals(accepted.get(0),accepted.get(1));
        checkTerminal(id,accepted.get(0)?"COMPLETED":"DISPUTED");
        assertEquals(accepted.get(0)?"SOLD":"RESERVED",db.queryForObject("SELECT trade_status FROM product WHERE id=?",String.class,pid));
    }

    private long disputeFor(long id){
        service.act(2,id,"confirm",null);
        service.act(1,id,"disputes",new Action("review",null,null));
        return db.queryForObject("SELECT id FROM dispute WHERE order_id=?",Long.class,id);
    }

    @Test void evidenceAndRuling() throws Exception {
        long id=book(2,booking(fixture(),0)),d=disputeFor(id);
        community.claim(5,d);
        var proof=new com.hzx.market.service.CommunityService.Proof("last statement",null);
        var accepted=race(()->community.append(1,d,proof),()->community.decide(5,d,"COMPLETE","verified"));
        assertTrue(accepted.get(1));
        checkTerminal(id,"COMPLETED");
        assertThrows(Failure.class,()->community.append(1,d,proof));
        assertEquals(accepted.get(0)?1:0,count("dispute_evidence WHERE dispute_id=?",d));
    }

    @Test void competingHandlersAndRulings() throws Exception {
        long id=book(2,booking(fixture(),0)),d=disputeFor(id);
        String name="test-admin-"+UUID.randomUUID();
        db.update("INSERT INTO account(username,password_hash,role,nickname) VALUES(?,'disabled','ADMIN','test')",name);
        long second=db.queryForObject("SELECT id FROM account WHERE username=?",Long.class,name);
        var claims=race(()->community.claim(5,d),()->community.claim(second,d));
        assertNotEquals(claims.get(0),claims.get(1));
        long handler=claims.get(0)?5:second;
        assertThrows(Failure.class,()->community.messages(handler==5?second:5,d,0));
        var decisions=race(()->community.decide(handler,d,"COMPLETE","yes"),()->community.decide(handler,d,"CANCEL","no"));
        assertNotEquals(decisions.get(0),decisions.get(1));
        checkTerminal(id,decisions.get(0)?"COMPLETED":"CANCELLED");
        assertThrows(Failure.class,()->community.messages(handler,d,0));
    }

    @Test void rollbackAndDeadlines() {
        long pid=fixture();
        Booking bad=new Booking(pid,booking(2,0).slotId(),1,"bad-"+pid);
        assertThrows(Failure.class,()->book(2,bad));
        assertEquals("FREE",db.queryForObject("SELECT trade_status FROM product WHERE id=?",String.class,pid));
        assertEquals(1,db.queryForObject("SELECT version FROM product WHERE id=?",Integer.class,pid));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM trade_order WHERE product_id=?",Integer.class,pid));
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
