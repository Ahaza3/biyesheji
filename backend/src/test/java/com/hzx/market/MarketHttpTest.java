package com.hzx.market;

import com.hzx.market.config.SessionGuard;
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
    }

    @Test void editsAndSlots() throws Exception {
        call(3,patch("/products/2"),"{\"version\":1,\"price\":99}").andExpect(status().isNotFound());
        call(1,put("/products/2/slots"),"{\"version\":1,\"slots\":[]}").andExpect(status().isOk());
        call(3,get("/products/2"),"").andExpect(jsonPath("$.data.availability").value("NO_SLOTS"));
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
