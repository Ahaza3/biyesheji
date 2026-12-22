package com.hzx.market;

import com.hzx.market.common.Api.Failure;
import com.hzx.market.service.*;
import com.hzx.market.service.GovernanceService.*;
import com.hzx.market.mapper.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named="DB_URL", matches="jdbc:mysql://localhost:3306/campus_market_test_[0-9]+.*")
class CommunityTest {
    @Autowired TradeService trade;
    @Autowired CommunityService community;
    @Autowired GovernanceService governance;
    @Autowired ProductMapper products;
    @Autowired ProductService market;
    @Autowired AccountService accounts;
    @Autowired GovernanceMapper admin;
    @Autowired CommunityMapper social;
    @Autowired JdbcTemplate db;
    @Autowired org.apache.ibatis.session.SqlSession sqlSession;

    long number(String sql){return db.queryForObject(sql,Long.class);}
    long id(Object row,String key){return Long.parseLong(((Map<?,?>)row).get(key).toString());}
    long book(){
        long slot=number("SELECT MIN(id) FROM meetup_slot WHERE product_id=2");
        return id(trade.book(2,new TradeService.Booking(2,slot,1,UUID.randomUUID().toString())),"orderId");
    }
    long dispute(long oid){
        trade.send(2,oid,"private");
        trade.act(1,oid,"confirm",null);
        return id(trade.act(2,oid,"disputes",new TradeService.Action("reason",null,null)),"disputeId");
    }
    Decision result(String action){return new Decision(action,"reason",null,null,null,null,null);}

    @Test void claimAndClose(){
        long oid=book(),d=dispute(oid);
        var proof=new CommunityService.Proof("proof",null);
        community.append(1,d,proof);
        community.append(2,d,proof);
        assertEquals(1,((List<?>)community.evidence(1,d,false,1)).size());
        assertThrows(Failure.class,()->community.messages(5,d,0));
        assertThrows(Failure.class,()->community.append(3,d,proof));
        community.claim(5,d);
        assertEquals(2,((List<?>)community.evidence(5,d,true,1)).size());
        assertTrue(community.messages(5,d,0).toString().contains("private"));
        community.decide(5,d,"COMPLETE","ok");
        community.decide(5,d,"COMPLETE","ok");
        assertEquals(1,number("SELECT COUNT(*) FROM settlement WHERE order_id="+oid));
        assertThrows(Failure.class,()->community.messages(5,d,0));
        assertThrows(Failure.class,()->community.append(1,d,proof));
        assertThrows(Failure.class,()->community.decide(5,d,"CANCEL","no"));
        community.review(2,oid,new CommunityService.Review(4,null,null));
    }

    @Test void cancelRequiresRelist(){
        long d=dispute(book());
        community.claim(5,d);
        community.decide(5,d,"CANCEL","no");
        assertEquals("RULING",products.lock(2).get("pause_reason"));
        assertEquals(1,id(admin.stats(null,null),"cancelledCount")-number("SELECT COUNT(*) FROM trade_order WHERE status='CANCELLED' AND product_id<>2"));
    }

    @Test void reviewPrivacyAndModeration(){
        long oid=book();
        trade.send(2,oid,"not selected");
        long mid=id(trade.send(1,oid,"selected"),"id");
        trade.act(1,oid,"confirm",null);
        trade.act(2,oid,"confirm",null);
        var review=new CommunityService.Review(1,List.of("tag"),"blind");
        long rid=id(community.review(2,oid,review),"id");
        assertTrue(social.reviews(1,null,0).isEmpty());
        assertFalse(community.notifications(1,null,false,1).toString().contains("blind"));
        community.review(1,oid,new CommunityService.Review(5,null,null));
        assertEquals(1,social.reviews(1,"SELLER",0).size());
        long report=id(governance.report(1,new Report("MALICIOUS","problem",null,rid,null,oid,List.of(mid),null)),"reportId");
        assertFalse(governance.reportDetail(null,report).toString().contains("not selected"));
        governance.resolve(5,report,result("INVALIDATE"));
        assertTrue(social.reviews(1,"SELLER",0).isEmpty());
        assertEquals(1,social.reviews(2,"BUYER",0).size());
        assertThrows(Failure.class,()->community.review(2,oid,review));
    }

    private long complete(long product,long buyer,long seller){
        long slot=number("SELECT MIN(id) FROM meetup_slot WHERE product_id="+product);
        long oid=id(trade.book(buyer,new TradeService.Booking(product,slot,1,UUID.randomUUID().toString())),"orderId");
        trade.act(buyer,oid,"confirm",null);
        trade.act(seller,oid,"confirm",null);
        return oid;
    }

    private void score(Object page,String role,int count,double average){
        var credit=(Map<?,?>)((Map<?,?>)page).get("credit");
        var row=(Map<?,?>)credit.get(role);
        assertEquals(count,id(row,"count"));
        assertEquals(average,((Number)row.get("average")).doubleValue(),0.001);
    }

    @Test void roleCreditAfterModeration(){
        long low=complete(2,2,1),high=complete(3,3,1),buy=complete(12,1,2);
        for(long oid:new long[]{low,high,buy})
            community.review(1,oid,new CommunityService.Review(5,null,null));
        long rid=id(community.review(2,low,new CommunityService.Review(1,null,"reported")),"reviewId");
        community.review(3,high,new CommunityService.Review(5,null,null));
        community.review(2,buy,new CommunityService.Review(4,null,null));
        var before=community.reviewPage(1,"SELLER",1);
        score(before,"overall",3,3.33);
        score(before,"seller",2,3);
        score(before,"buyer",1,4);
        assertEquals(2,((List<?>)before.get("items")).size());
        long report=id(governance.report(1,new Report("ABUSE","problem",null,rid,null,low,null,null)),"reportId");
        governance.resolve(5,report,result("INVALIDATE"));
        var after=community.reviewPage(1,"BUYER",1);
        score(after,"overall",2,4.5);
        score(after,"seller",1,5);
        score(after,"buyer",1,4);
        assertEquals(social.reviews(1,"BUYER",0),after.get("items"));
        assertNull(trade.detail(1,low).get("receivedReviewId"));
    }

    @Test void reviewPageBoundary(){
        for(int i=1;i<=21;i++){
            db.update("""
                INSERT INTO product(seller_id,category_id,title,description,price,area,condition_code,published_at)
                SELECT seller_id,category_id,title,description,price,area,condition_code,NOW() FROM product WHERE id=2
                """);
            long product=number("SELECT LAST_INSERT_ID()");
            db.update("INSERT INTO meetup_slot(product_id,start_at,end_at,place) VALUES(?,NOW()+INTERVAL 1 DAY,NOW()+INTERVAL 2 DAY,'a')",product);
            long oid=complete(product,2,1);
            community.review(1,oid,new CommunityService.Review(4,null,null));
            community.review(2,oid,new CommunityService.Review(5,null,"text-"+i));
            if(i==20)assertEquals(false,community.reviewPage(1,"SELLER",1).get("hasMore"));
        }
        var first=community.reviewPage(1,"SELLER",1);
        var second=community.reviewPage(1,"SELLER",2);
        assertEquals(true,first.get("hasMore"));
        assertEquals(20,((List<?>)first.get("items")).size());
        assertEquals(false,second.get("hasMore"));
        assertEquals(1,((List<?>)second.get("items")).size());
        assertEquals("text-1",((Map<?,?>)((List<?>)second.get("items")).get(0)).get("body"));
        assertEquals(List.of(),community.reviewPage(1,"BUYER",1).get("items"));
    }

    @Test void noReviewAtDeadline(){
        long oid=book();
        trade.act(1,oid,"confirm",null);
        trade.act(2,oid,"confirm",null);
        db.update("UPDATE trade_order SET completed_at=NOW(3)-INTERVAL 7 DAY WHERE id=?",oid);
        community.publishDue(oid);
        for(long uid:new long[]{1,2})
            assertThrows(Failure.class,()->community.review(uid,oid,new CommunityService.Review(5,null,null)));
        assertEquals(0,number("SELECT COUNT(*) FROM review WHERE order_id="+oid));
        assertEquals(0,number("SELECT COUNT(*) FROM notification WHERE event_key='PUBLIC:"+oid+"'"));
    }

    @Test void singleReviewDeadline(){
        long oid=book();
        trade.act(1,oid,"confirm",null);
        trade.act(2,oid,"confirm",null);
        var review=new CommunityService.Review(4,null,null);
        community.review(1,oid,review);
        db.update("UPDATE trade_order SET completed_at=NOW(3)-INTERVAL 7 DAY WHERE id=?",oid);
        assertTrue(social.due().contains(oid));
        community.publishDue(oid);
        assertEquals(1,social.reviews(2,null,0).size());
        assertThrows(Failure.class,()->community.review(2,oid,review));
    }

    @Test void sellerRestrictionAffectsBookingButNotPublicInformation(){
        var query=new ProductService.Query("market",2L,2L,null,null,null,null,null,null,null,1,0);
        var before=(Map<?,?>)market.read(query);
        assertTrue(((List<?>)before.get("allowedActions")).contains("BOOK"));
        governance.impose(5,new Penalty(1,null,"TEMP",3,"hold"));
        var after=(Map<?,?>)market.read(query);
        assertEquals("UNAVAILABLE",after.get("availability"));
        assertEquals(List.of("FAVORITE"),after.get("allowedActions"));
        assertEquals(before.get("title"),after.get("title"));
        assertTrue(products.feed(2L,"PERSONAL",null,10,0).isEmpty());
        assertThrows(Failure.class,this::book);
    }

    @Test void restrictionsAndAppeals(){
        long p=id(governance.impose(5,new Penalty(1,null,"TEMP",7,"a")),"id");
        long q=id(governance.impose(5,new Penalty(1,null,"PERMANENT",null,"b")),"id");
        assertThrows(Failure.class,this::book);
        long first=id(governance.appeal(1,p,new Appeal("a",null)),"appealId");
        governance.decideAppeal(5,first,new Decision(null,null,null,"REDUCE","ok","WARNING",null));
        assertEquals(true,accounts.profile(1).get("tradeRestricted"));
        long second=id(governance.appeal(1,q,new Appeal("b",null)),"appealId");
        governance.decideAppeal(5,second,new Decision(null,null,null,"REVOKE","ok",null,null));
        assertEquals(false,accounts.profile(1).get("tradeRestricted"));
        assertThrows(Failure.class,()->governance.appeal(1,q,new Appeal("c",null)));
    }

    private ProductService.Query mine(){
        return new ProductService.Query("mine",1L,2L,null,null,null,null,null,null,null,1,0);
    }

    private void revise(int version,String description){
        var patch=com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        market.patch(1,2,patch.put("version",version).put("description",description),false);
    }

    @Test void autoCancellationIsNotSellerRevision(){
        long oid=book();
        trade.takedown(5,2,2,"修正描述");
        assertEquals("CANCELLED",trade.detail(2,oid).get("status"));
        int version=(int)products.lock(2).get("version");
        assertThrows(Failure.class,()->governance.submit(1,2,version));
        assertEquals(List.of("EDIT"),((Map<?,?>)market.read(mine())).get("allowedActions"));
        revise(version,"补充书页破损说明");
        assertEquals(List.of("EDIT","RESUBMIT"),((Map<?,?>)market.read(mine())).get("allowedActions"));
        governance.submit(1,2,version+1);
        assertThrows(Failure.class,()->governance.submit(1,2,version+1));
        assertEquals(1,admin.audits(null,2L,"PENDING",0).size());
    }

    @Test void unchangedSaveIsNotSellerRevision(){
        trade.takedown(5,2,1,"fix");
        var current=products.lock(2);
        assertThrows(Failure.class,()->revise(2,(String)current.get("description")));
        assertEquals(2,products.lock(2).get("version"));
        assertThrows(Failure.class,()->governance.submit(1,2,2));
    }

    @Test void auditVersion(){
        trade.takedown(5,2,1,"fix");
        assertThrows(Failure.class,()->governance.submit(1,2,2));
        revise(2,"corrected");
        governance.submit(1,2,3);
        long a=id(admin.audits(null,2L,"PENDING",0).get(0),"id");
        assertThrows(Failure.class,()->governance.audit(5,a,new Decision("APPROVE","ok",3,null,null,null,null)));
        governance.audit(5,a,new Decision("APPROVE","ok",4,null,null,null,null));
        assertEquals("NORMAL",products.lock(2).get("audit_status"));
    }

    @Test void rejectionStartsNewRevisionRound(){
        trade.takedown(5,2,1,"补充说明");
        revise(2,"第一次修改");
        governance.submit(1,2,3);
        long a=id(admin.audits(null,2L,"PENDING",0).get(0),"id");
        governance.audit(5,a,new Decision("REJECT","补充图片",4,null,null,null,null));
        assertThrows(Failure.class,()->governance.submit(1,2,5));
        assertEquals(List.of("EDIT"),((Map<?,?>)market.read(mine())).get("allowedActions"));
        revise(5,"第二次修改");
        governance.submit(1,2,6);
        assertEquals(1,admin.audits(null,2L,"PENDING",0).size());
    }

    @Test void penaltyHistoryAndExpiry(){
        long pid=id(governance.impose(5,new Penalty(2,null,"TEMP",7,"违规")),"id");
        assertEquals("ACTIVE",admin.penalties(2,pid,0).get(0).get("penaltyState"));
        assertTrue(admin.penalties(3,pid,0).isEmpty());
        assertThrows(Failure.class,()->governance.appeal(3,pid,new Appeal("other",null)));
        long appeal=id(governance.appeal(2,pid,new Appeal("说明",null)),"appealId");
        governance.decideAppeal(5,appeal,new Decision(null,null,null,"REDUCE","减为三天","TEMP",3));
        var row=admin.penalties(2,pid,0).get(0);
        assertNotNull(row.get("appealedAt"));
        assertNotNull(row.get("decidedAt"));
        assertEquals(3,number("SELECT TIMESTAMPDIFF(DAY,starts_at,ends_at) FROM penalty WHERE id="+pid));
        db.update("UPDATE penalty SET starts_at=NOW(3)-INTERVAL 3 DAY,ends_at=NOW(3) WHERE id=?",pid);
        // Direct JDBC fixture changes bypass MyBatis' transaction-local cache.
        sqlSession.clearCache();
        assertEquals("EXPIRED",admin.penalties(2,pid,0).get(0).get("penaltyState"));
        assertEquals(false,accounts.profile(2).get("tradeRestricted"));
        assertEquals(2,number("SELECT COUNT(*) FROM notification WHERE target_type='PENALTY' AND target_id="+pid+" AND recipient_id=2"));
        assertEquals(0,number("SELECT COUNT(*) FROM notification WHERE target_type='PENALTY' AND target_id="+pid+" AND recipient_id<>2"));
    }

    @Test void notificationPagesAndUnreadFilter(){
        for(int i=1;i<=20;i++)social.notice(4,"SYSTEM","ACCOUNT",4,"消息"+i,"body","page-"+i);
        var full=(Map<?,?>)community.notifications(4,"SYSTEM",true,1);
        assertEquals(false,full.get("hasMore"));
        assertEquals(20,((List<?>)full.get("items")).size());
        social.notice(4,"SYSTEM","ACCOUNT",4,"消息21","body","page-21");
        social.notice(4,"AUDIT","ACCOUNT",4,"审核","body","page-audit");
        var first=(Map<?,?>)community.notifications(4,"SYSTEM",true,1);
        assertEquals(true,first.get("hasMore"));
        assertEquals(20,((List<?>)first.get("items")).size());
        assertEquals(22L,first.get("total"));
        assertEquals(21L,((Map<?,?>)first.get("byCategory")).get("SYSTEM"));
        var second=(Map<?,?>)community.notifications(4,"SYSTEM",true,2);
        assertEquals(false,second.get("hasMore"));
        var rows=(List<?>)second.get("items");
        assertEquals(1,rows.size());
        assertEquals("消息1",((Map<?,?>)rows.get(0)).get("title"));
        community.read(4,null,id(full,"throughId"));
        var remaining=(Map<?,?>)community.notifications(4,"SYSTEM",true,1);
        assertEquals(1,((List<?>)remaining.get("items")).size());
        assertEquals(2L,remaining.get("total"));
    }

    @Test void messageDirectionUsesAccountNotNickname(){
        db.update("UPDATE account SET nickname='同学' WHERE id IN (1,2)");
        long oid=book();
        long first=id(trade.send(2,oid,"买家留言"),"id");
        trade.send(1,oid,"卖家留言");
        var inbox=community.notifications(2,"INTERACTION",false,1).toString();
        assertTrue(inbox.contains("orderTitle=高等数学"));
        assertFalse(inbox.contains("卖家留言"));
        social.notice(4,"TRADE","ORDER",oid,"旧通知","body","orphan");
        assertFalse(community.notifications(4,null,false,1).toString().contains("高等数学"));
        for(long viewer:new long[]{1,2}){
            var page=(Map<?,?>)trade.messages(viewer,oid,0);
            var rows=(List<?>)page.get("items");
            assertEquals(viewer==2,((Map<?,?>)rows.get(0)).get("mine"));
            assertEquals(viewer==1,((Map<?,?>)rows.get(1)).get("mine"));
            assertFalse(page.toString().contains("senderId"));
            var next=(Map<?,?>)trade.messages(viewer,oid,first);
            assertEquals(1,((List<?>)next.get("items")).size());
        }
        assertThrows(Failure.class,()->trade.messages(3,oid,0));
    }

    @Test void notificationBoundary(){
        social.notice(1,"SYSTEM","ACCOUNT",1,"first","body","a");
        long through=id(community.counts(1),"throughId");
        social.notice(1,"SYSTEM","ACCOUNT",1,"next","body","b");
        social.notice(2,"SYSTEM","ACCOUNT",2,"other","body","c");
        community.read(1,null,through);
        assertEquals(1,social.notifications(1,"SYSTEM",true,Long.MAX_VALUE,0).size());
        assertEquals(1,social.notifications(2,"SYSTEM",true,Long.MAX_VALUE,0).size());
        assertThrows(Failure.class,()->community.read(2,through,through));
    }

    @Test void selectedMessagesOnly(){
        long oid=book();
        trade.send(2,oid,"first");
        long other=number("SELECT MIN(id) FROM meetup_slot WHERE product_id=1");
        long next=id(trade.book(2,new TradeService.Booking(1,other,1,"second")),"orderId");
        long mid=id(trade.send(1,next,"secret"),"id");
        assertThrows(Failure.class,()->governance.report(2,new Report("THREAT","bad",null,null,1L,oid,null,null)));
        assertThrows(Failure.class,()->governance.report(2,new Report("HARASS","bad",null,null,1L,oid,List.of(mid),null)));
        assertThrows(Failure.class,()->governance.report(3,new Report("ABUSE","bad",null,null,1L,oid,null,null)));
    }

    @Test void hiddenTextKeepsStars(){
        long oid=complete(2,2,1);
        var review=new CommunityService.Review(3,List.of("准时"),"original");
        long rid=id(community.review(2,oid,review),"id");
        community.review(1,oid,review);
        long report=id(governance.report(1,new Report("ABUSE","bad",null,rid,null,oid,null,null)),"reportId");
        governance.resolve(5,report,result("HIDE"));
        var published=social.reviews(1,"SELLER",0).get(0);
        assertNull(published.get("body"));
        assertEquals(3,id(published,"stars"));
        var page=community.reviewPage(1,null,1);
        score(page,"overall",1,3);
        score(page,"seller",1,3);
        assertFalse(page.toString().contains("original"));
        var detail=trade.detail(1,oid);
        assertNull(detail.get("receivedBody"));
        assertEquals(3,id(detail,"receivedStars"));
        assertTrue(detail.get("receivedTags").toString().contains("准时"));
        assertEquals(1,number("SELECT COUNT(*) FROM review WHERE recipient_id=1 AND invalidated_at IS NULL"));
    }

    @Test void warningAndUpholdPreserveExistingOrder(){
        governance.impose(5,new Penalty(2,null,"WARNING",null,"warn"));
        long oid=book();
        long pid=id(governance.impose(5,new Penalty(2,null,"TEMP",3,"hold")),"id");
        var original=admin.penalties(2,pid,0).get(0).get("endsAt");
        long aid=id(governance.appeal(2,pid,new Appeal("why",null)),"appealId");
        governance.decideAppeal(5,aid,new Decision(null,null,null,"UPHOLD","verified",null,null));
        assertEquals(original,admin.penalties(2,pid,0).get(0).get("endsAt"));
        assertEquals(true,accounts.profile(2).get("tradeRestricted"));
        trade.act(2,oid,"confirm",null);
        trade.act(1,oid,"confirm",null);
        assertEquals("COMPLETED",trade.detail(2,oid).get("status"));
    }

    @Test void thresholdAndAvailability(){
        for(long pid:new long[]{1,1,2})market.behavior(2L,pid,"view");
        assertEquals("ROUND_ROBIN",products.feed(2L,"PERSONAL",null,10,0).get(0).get("mode"));
        market.behavior(2L,3,"view");
        market.pause(1,1,1,true);
        products.clearSlots(2);
        var items=products.feed(2L,"PERSONAL",null,20,0);
        assertEquals("PERSONAL",items.get(0).get("mode"));
        assertTrue(items.stream().noneMatch(row->Set.of("1","2","12").contains(row.get("id"))));
        assertEquals(items.size(),items.stream().map(row->row.get("id")).distinct().count());
        assertTrue(products.feed(2L,"LATEST",null,20,0).stream().anyMatch(row->"2".equals(row.get("id"))));
    }

    @Test void statisticsByEventTime(){
        var from=java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")).minusMinutes(5);
        long before=id(admin.stats(from,null),"completedCount");
        long oid=book();
        trade.act(1,oid,"confirm",null);
        trade.act(2,oid,"confirm",null);
        var stats=admin.stats(from,null);
        assertEquals(before+1,id(stats,"completedCount"));
        var rows=admin.orders(null,"COMPLETED","completedAt",from,null,0);
        assertEquals(before+1,rows.size());
        assertEquals(rows.stream().map(r->(java.math.BigDecimal)r.get("agreedPrice")).reduce(java.math.BigDecimal.ZERO,java.math.BigDecimal::add),stats.get("simulatedAmount"));
        assertEquals(0,id(admin.stats(from,from),"completedCount"));
    }

    @Test void ranking(){
        assertEquals("ROUND_ROBIN",products.feed(null,"PERSONAL",null,10,0).get(0).get("mode"));
        market.behavior(2L,2,"view");
        market.behavior(2L,2,"view");
        market.behavior(null,2,"view");
        market.behavior(1L,2,"view");
        market.behavior(2L,2,"favorite");
        assertEquals(4,id(products.feed(2L,"HOT",null,10,0).get(0),"heat"));
        for(int i=0;i<10;i++){
            db.update("INSERT INTO product(seller_id,category_id,title,description,price,area,condition_code,published_at) SELECT seller_id,category_id,title,description,price,area,condition_code,NOW() FROM product WHERE id=2");
            db.update("INSERT INTO meetup_slot(product_id,start_at,end_at,place) VALUES(LAST_INSERT_ID(),NOW()+INTERVAL 1 DAY,NOW()+INTERVAL 2 DAY,'a')");
        }
        var rows=products.feed(2L,"PERSONAL",null,10,0);
        assertEquals("PERSONAL",rows.get(0).get("mode"));
        assertEquals(8,rows.stream().filter(row->id(row,"preferred")==1).count());
        market.behavior(2L,2,"remove");
        assertEquals(1,id(products.feed(2L,"HOT",null,10,0).get(0),"heat"));
    }
}
