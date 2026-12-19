package com.hzx.market;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="DB_URL", matches="jdbc:mysql://localhost:3306/campus_market_test_[0-9]+.*")
@Transactional
class SchemaTest {
    @Autowired JdbcTemplate db;

    private void reject(String sql, int code) {
        var failure=assertThrows(DataIntegrityViolationException.class, ()->db.update(sql));
        assertEquals(code, ((java.sql.SQLException)failure.getMostSpecificCause()).getErrorCode());
    }

    @Test void constraints() {
        assertEquals(22,db.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()",Integer.class));
        reject("UPDATE account SET student_id=1,verified_at=NOW() WHERE id=4",1062);
        String insert="""
            INSERT INTO trade_order(product_id,slot_id,buyer_id,seller_id,request_no,agreed_price,snapshot,start_at,end_at,due_at)
            SELECT 2,id,3,1,UUID(),30,JSON_OBJECT(),start_at,end_at,end_at + INTERVAL 2 HOUR
            FROM meetup_slot WHERE product_id=
            """;
        reject(insert+"1 LIMIT 1",1452);
        String first=insert+"2 ORDER BY id LIMIT 1";
        String second=insert+"2 ORDER BY id DESC LIMIT 1";
        assertEquals(1,db.update(first));
        reject(second,1062);
        long id=db.queryForObject("SELECT id FROM trade_order WHERE active_product_id=2",Long.class);
        db.update("UPDATE trade_order SET status='CANCELLED',cancelled_at=NOW(),cancel_reason='test',cancel_source='BUYER',due_at=NULL WHERE id=?",id);
        assertEquals(1,db.update(second));
        db.update("UPDATE trade_order SET status='COMPLETED',buyer_confirmed_at=NOW(),seller_confirmed_at=NOW(),completed_at=NOW(),completion_type='BOTH',due_at=NULL WHERE active_product_id=2");
        long done=db.queryForObject("SELECT MAX(id) FROM trade_order WHERE product_id=2",Long.class);
        String paid="INSERT INTO settlement(order_id,amount,settled_at,source) VALUES("+done+",30,NOW(),'BOTH')";
        db.update(paid);
        reject(paid,1062);
        String rating="INSERT INTO review(order_id,author_id,recipient_id,recipient_role,stars) VALUES("+done+",3,1,'SELLER',5)";
        db.update(rating);
        reject(rating,1062);
        db.update("INSERT INTO penalty(user_id,admin_id,reason,original_type,current_type,starts_at) VALUES(4,5,'test','WARNING','WARNING',NOW())");
        String appeal="INSERT INTO appeal(penalty_id,reason) SELECT MAX(id),'test' FROM penalty WHERE user_id=4";
        db.update(appeal);
        reject(appeal,1062);
    }
}
