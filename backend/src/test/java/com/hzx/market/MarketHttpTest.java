package com.hzx.market;

import com.hzx.market.config.SessionGuard;
import com.hzx.market.service.ImageStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.mock.web.MockMultipartFile;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named="DB_URL",matches="jdbc:mysql://localhost:3306/campus_market_test_[0-9]+.*")
class MarketHttpTest {
    @Autowired MockMvc http;
    @Autowired JdbcTemplate db;
    @Autowired ImageStore images;
    @Autowired ObjectMapper json;
    @Autowired com.hzx.market.service.TradeService trade;

    private MockHttpSession session(long uid) {
        var session=new MockHttpSession();
        if(uid!=0)session.setAttribute("uid",uid);
        return session;
    }

    private ResultActions call(long uid, MockHttpServletRequestBuilder request, String body) throws Exception {
        var session=session(uid);
        return http.perform(request.session(session).header("X-CSRF-Token",SessionGuard.token(session))
            .contentType("application/json").content(body));
    }

    @Test void communityRoutes() throws Exception {
        for(String path:new String[]{"disputes","reports","appeals","orders","stats","product-audits"}){
            call(1,get("/admin/"+path),"").andExpect(status().isForbidden());
            call(5,get("/admin/"+path),"").andExpect(status().isOk());
        }
        call(0,get("/notifications"),"").andExpect(status().isUnauthorized());
        call(2,post("/orders/1/reviews"),"{\"stars\":1.5}").andExpect(status().isBadRequest());
        call(0,get("/feed").param("channel","HOT"),"").andExpect(status().isOk());
    }

    @Test void bookingLookupIsPrivateAndDoesNotWrite() throws Exception {
        long slot=db.queryForObject("SELECT MIN(id) FROM meetup_slot WHERE product_id=2",Long.class);
        String query="/orders/booking?productId=2&slotId="+slot+"&version=1&requestNo=lost-response";
        String body="""
                {"productId":2,"slotId":%d,"version":1,"requestNo":"lost-response"}
                """.formatted(slot);
        call(0,get(query),"").andExpect(status().isUnauthorized());
        call(2,get(query),"").andExpect(status().isOk()).andExpect(jsonPath("$.data.found").value(false));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM trade_order WHERE product_id=2",Integer.class));
        var response=call(2,post("/orders"),body).andExpect(status().isCreated()).andReturn().getResponse();
        String id=json.readTree(response.getContentAsByteArray()).path("data").path("orderId").asText();
        for(long uid:new long[]{1,3,5})
            call(uid,get(query),"").andExpect(status().isOk()).andExpect(jsonPath("$.data.found").value(false))
                .andExpect(jsonPath("$.data.orderId").doesNotExist());
        call(2,get(query),"").andExpect(jsonPath("$.data.found").value(true))
            .andExpect(jsonPath("$.data.orderId").value(id)).andExpect(jsonPath("$.data.snapshot").doesNotExist());
        call(2,post("/orders"),body).andExpect(status().isOk()).andExpect(jsonPath("$.data.orderId").value(id));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM trade_order WHERE product_id=2",Integer.class));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM notification WHERE event_key=?",Integer.class,"ORDER:"+id+":WAITING"));
    }

    @Test void changedBookingInputsCannotRecoverOrReplaceOrder() throws Exception {
        long slot=db.queryForObject("SELECT MIN(id) FROM meetup_slot WHERE product_id=2",Long.class);
        long other=db.queryForObject("SELECT MAX(id) FROM meetup_slot WHERE product_id=2",Long.class);
        var booking=new com.hzx.market.service.TradeService.Booking(2,slot,1,"match-input");
        String id=trade.book(2,booking).get("orderId").toString();
        for(var changed:new long[][]{{2,other,1},{3,slot,1},{2,slot,2}}){
            var lookup=get("/orders/booking?productId={p}&slotId={s}&version={v}&requestNo=match-input",
                    changed[0],changed[1],changed[2]);
            call(2,lookup,"").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REQUEST_CONFLICT"));
            call(2,post("/orders"),"""
                {"productId":%d,"slotId":%d,"version":%d,"requestNo":"match-input"}
                """.formatted(changed[0],changed[1],changed[2])).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REQUEST_CONFLICT"));
        }
        call(2,get("/orders/booking?productId=2&slotId="+slot+"&version=1&requestNo="),"").andExpect(status().isBadRequest());
        assertEquals("WAITING",trade.detail(2,Long.parseLong(id)).get("status"));
    }

    @Test void reviewReceiptAndPublicPage() throws Exception {
        long slot=db.queryForObject("SELECT MIN(id) FROM meetup_slot WHERE product_id=2",Long.class);
        var booking=new com.hzx.market.service.TradeService.Booking(2,slot,1,"http-review");
        long id=Long.parseLong(((java.util.Map<?,?>)trade.book(2,booking)).get("orderId").toString());
        trade.act(1,id,"confirm",null);
        trade.act(2,id,"confirm",null);
        String path="/orders/"+id+"/reviews";
        call(2,post(path),"{\"body\":\"missing stars\"}").andExpect(status().isBadRequest());
        call(3,post(path),"{\"stars\":4}").andExpect(status().isNotFound());
        call(2,post(path),"{\"stars\":5,\"body\":\"blind\"}").andExpect(status().isOk());
        call(2,get("/orders/"+id),"").andExpect(jsonPath("$.data.myReviewId").exists());
        call(1,get("/orders/"+id),"").andExpect(jsonPath("$.data.myReviewId").doesNotExist())
            .andExpect(jsonPath("$.data.receivedReviewId").doesNotExist());
        var page=get("/users/1/reviews").param("includeCredit","true").param("recipientRole","SELLER");
        http.perform(page).andExpect(jsonPath("$.data.items").isEmpty()).andExpect(jsonPath("$.data.credit.overall.count").value(0));
        call(1,post(path),"{\"stars\":4}").andExpect(status().isOk());
        http.perform(page).andExpect(jsonPath("$.data.items[0].body").value("blind"))
            .andExpect(jsonPath("$.data.items[0].authorId").doesNotExist())
            .andExpect(jsonPath("$.data.credit.seller.average").value(5)).andExpect(jsonPath("$.data.hasMore").value(false));
        http.perform(get("/users/1/reviews")).andExpect(jsonPath("$.data[0].body").value("blind"));
        http.perform(get("/users/1/reviews").param("includeCredit","true").param("recipientRole","ADMIN"))
            .andExpect(status().isBadRequest());
    }

    @Test void inspectionIsSeparateFromStudentActivity() throws Exception {
        call(2,get("/admin/products/2"),"").andExpect(status().isForbidden());
        call(5,get("/admin/products/2"),"").andExpect(status().isOk())
            .andExpect(jsonPath("$.data.description").exists()).andExpect(jsonPath("$.data.images[0]").exists())
            .andExpect(jsonPath("$.data.username").doesNotExist()).andExpect(jsonPath("$.data.messages").doesNotExist());
        call(5,put("/me/favorites/2"),"").andExpect(status().isForbidden());
        call(5,post("/products/2/views"),"").andExpect(status().isOk());
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM browse_history WHERE user_id=5",Integer.class));
    }

    @Test void gateAndPrivacy() throws Exception {
        call(0,post("/orders"),"{}").andExpect(status().isUnauthorized());
        call(0,post("/products"),"{}").andExpect(status().isUnauthorized());
        call(4,post("/products"),"{}").andExpect(status().isForbidden());
        call(2,get("/admin/products"),"").andExpect(status().isForbidden());
        call(5,get("/admin/products"),"").andExpect(status().isOk());
        call(2,patch("/me"),"{\"role\":\"ADMIN\"}").andExpect(status().isBadRequest());
        call(2,patch("/me"),"{\"nickname\":\"Demo\",\"bio\":\"Book lover\"}").andExpect(status().isOk());
        http.perform(get("/users/2")).andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("Demo"))
            .andExpect(jsonPath("$.data.bio").value("Book lover")).andExpect(jsonPath("$.data.verified").value(true))
            .andExpect(jsonPath("$.data.username").doesNotExist()).andExpect(jsonPath("$.data.studentNo").doesNotExist())
            .andExpect(jsonPath("$.data.realName").doesNotExist()).andExpect(jsonPath("$.data.role").doesNotExist());
    }

    @Test void searchAndFavorites() throws Exception {
        http.perform(get("/products").param("categoryId","2").param("keyword","高等数学")
                .param("minPrice","10").param("maxPrice","50").param("conditionCode","8成新"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        http.perform(get("/products").param("keyword","NoMatch-987654"))
            .andExpect(jsonPath("$.data.total").value(0));
        for(int i=0;i<2;i++)call(2,put("/me/favorites/2"),"").andExpect(status().isOk());
        call(2,get("/me/favorites"),"").andExpect(jsonPath("$.data.total").value(1));
        call(3,get("/me/favorites"),"").andExpect(jsonPath("$.data.total").value(0));
        call(1,post("/products/2/pause"),"{\"version\":1}").andExpect(status().isOk());
        call(2,get("/products/2"),"").andExpect(status().isNotFound());
        call(2,get("/me/favorites"),"").andExpect(jsonPath("$.data.items[0].title").doesNotExist());
        call(1,post("/products/2/relist"),"{\"version\":2}").andExpect(status().isOk());
        call(2,get("/me/favorites"),"").andExpect(jsonPath("$.data.items[0].title").exists());
        call(2,delete("/me/favorites/2"),"").andExpect(status().isOk());
        call(2,get("/me/favorites"),"").andExpect(jsonPath("$.data.total").value(0));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM favorite WHERE user_id=2 AND product_id=2 AND removed_at IS NOT NULL",Integer.class));
        call(2,put("/me/favorites/2"),"").andExpect(status().isOk());
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM favorite WHERE user_id=2 AND product_id=2",Integer.class));
        call(2,get("/me/favorites"),"").andExpect(jsonPath("$.data.total").value(1));
    }

    @Test void editsAndSlots() throws Exception {
        call(3,patch("/products/2"),"{\"version\":1,\"price\":99}").andExpect(status().isNotFound());
        call(1,put("/products/2/slots"),"{\"version\":1,\"slots\":[]}").andExpect(status().isOk());
        call(3,get("/products/2"),"").andExpect(jsonPath("$.data.availability").value("NO_SLOTS"));
        call(3,put("/me/favorites/2"),"").andExpect(status().isOk());
        call(3,get("/me/favorites"),"").andExpect(jsonPath("$.data.items[0].title").exists());
        call(1,put("/products/2/slots"),"""
            {"version":2,"slots":[{"startAt":"2099-05-01T14:00","endAt":"2099-05-01T15:00","place":"A"}]}
            """).andExpect(status().isOk());
        long slot=db.queryForObject("SELECT id FROM meetup_slot WHERE product_id=2 AND removed_at IS NULL",Long.class);
        call(1,patch("/products/2"),"{\"version\":3,\"price\":50}").andExpect(status().isOk());
        call(3,get("/products/2"),"").andExpect(jsonPath("$.data.availability").value("AVAILABLE"))
            .andExpect(jsonPath("$.data.slots[0].id").value(String.valueOf(slot)));
        call(1,patch("/products/2"),"{\"version\":3,\"price\":31}").andExpect(status().isConflict());
        call(3,post("/orders"),"""
            {"productId":2,"slotId":%d,"requestNo":"test-slot","version":4}
            """.formatted(slot)).andExpect(status().isCreated());
        call(1,patch("/products/2"),"{\"version\":5,\"price\":60}").andExpect(status().isConflict());
        call(1,put("/products/2/slots"),"{\"version\":5,\"slots\":[]}").andExpect(status().isConflict());
    }

    @Test void publishAndFindTextbook() throws Exception {
        var png=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",png);
        var file=new MockMultipartFile("file","book.png","image/png",png.toByteArray());
        var session=session(1);
        var response=http.perform(multipart("/uploads").file(file).param("purpose","PRODUCT")
                .session(session).header("X-CSRF-Token",SessionGuard.token(session)))
            .andExpect(status().isCreated()).andReturn().getResponse();
        String key=json.readTree(response.getContentAsByteArray()).at("/data/fileKey").asText();
        var uploaded=images.find(key);
        try {
            String draft="""
                {"title":"回归测试教材","description":"无笔记","categoryId":2,"edition":"第三版",
                 "conditionCode":"9成新","price":28.50,"area":"一教","imageKeys":["%s"],
                 "slots":[{"startAt":"2099-03-01T12:00","endAt":"2099-03-01T13:00","place":"一教大厅"}]}
                """.formatted(key);
            for(String field:new String[]{"title","description","categoryId","conditionCode","price","area","imageKeys"}){
                var incomplete=(com.fasterxml.jackson.databind.node.ObjectNode)json.readTree(draft);
                incomplete.remove(field);
                call(1,post("/products"),incomplete.toString()).andExpect(status().isBadRequest());
            }
            call(2,post("/products"),draft).andExpect(status().isForbidden());
            var created=call(1,post("/products"),draft).andExpect(status().isCreated()).andReturn().getResponse();
            String id=json.readTree(created.getContentAsByteArray()).at("/data/id").asText();
            call(2,get("/products").param("keyword","回归测试").param("categoryId","2")
                .param("minPrice","28").param("maxPrice","29").param("conditionCode","9成新"),"")
                .andExpect(jsonPath("$.data.total").value(1)).andExpect(jsonPath("$.data.items[0].id").value(id));
            call(2,get("/products/"+id),"").andExpect(jsonPath("$.data.edition").value("第三版"))
                .andExpect(jsonPath("$.data.slots[0].place").value("一教大厅"));
        } finally {
            java.nio.file.Files.delete(uploaded);
        }
    }

    @Test void blockedSlotsRequireActualChange() throws Exception {
        trade.takedown(5,2,1,"调整面交安排");
        var detail=call(1,get("/me/products/2"),"").andReturn().getResponse();
        var slots=json.readTree(detail.getContentAsByteArray()).at("/data/slots");
        var input=json.createObjectNode().put("version",2);
        input.set("slots",slots);
        call(1,put("/products/2/slots"),input.toString()).andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("REVISION_REQUIRED"));
        ((com.fasterxml.jackson.databind.node.ObjectNode)slots.get(0)).put("place","图书馆南门");
        call(1,put("/products/2/slots"),input.toString()).andExpect(status().isOk());
        call(2,post("/products/2/resubmit"),"{\"version\":3}").andExpect(status().isForbidden());
        call(1,post("/products/2/resubmit"),"{\"version\":3}").andExpect(status().isOk());
        call(2,get("/products/2"),"").andExpect(status().isNotFound());
    }

    @Test void changingCategoryClearsHiddenFields() throws Exception {
        call(1,patch("/products/1"),"""
            {"version":1,"model":"X100","faultText":"左耳偶尔断连"}
            """).andExpect(status().isOk());
        call(2,get("/products/1"),"").andExpect(jsonPath("$.data.model").value("X100"))
            .andExpect(jsonPath("$.data.faultText").value("左耳偶尔断连"));
        call(1,patch("/products/1"),"""
            {"version":2,"categoryId":2,"edition":"第三版"}
            """).andExpect(status().isOk());
        call(2,get("/products/1"),"").andExpect(jsonPath("$.data.edition").value("第三版"))
            .andExpect(jsonPath("$.data.model").doesNotExist())
            .andExpect(jsonPath("$.data.faultText").doesNotExist());
        call(1,patch("/products/1"),"""
            {"version":3,"categoryId":4,"edition":"第三版"}
            """).andExpect(status().isOk());
        call(2,get("/products/1"),"").andExpect(jsonPath("$.data.edition").doesNotExist());
    }

    @Test void guestAndDailyViews() throws Exception {
        call(0,post("/products/2/views"),"").andExpect(status().isOk());
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM browse_history WHERE product_id=2",Integer.class));
        for(int day=0;day<3;day++) {
            for(int n=0;n<2;n++)call(2,post("/products/2/views"),"").andExpect(status().isOk());
            db.update("UPDATE browse_history SET viewed_at=CURRENT_DATE - INTERVAL ? DAY WHERE product_id=2 AND DATE(viewed_at)=CURRENT_DATE",2-day);
        }
        assertEquals(7,db.queryForObject("SELECT view_count FROM product WHERE id=2",Integer.class));
        assertEquals(3,db.queryForObject("SELECT COUNT(DISTINCT DATE(viewed_at)) FROM browse_history WHERE product_id=2",Integer.class));
        call(2,get("/me/history"),"").andExpect(jsonPath("$.data.total").value(1));
        call(3,get("/me/history"),"").andExpect(jsonPath("$.data.total").value(0));
    }
}
