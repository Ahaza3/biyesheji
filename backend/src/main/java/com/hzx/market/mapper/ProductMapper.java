package com.hzx.market.mapper;

import java.util.*;
import org.apache.ibatis.annotations.*;
import com.hzx.market.service.ProductService.*;

@Mapper
public interface ProductMapper {
    @Select("SELECT CAST(id AS CHAR) id,name FROM category WHERE enabled=1 ORDER BY sort_no,id")
    List<Map<String,Object>> categories();

    List<Map<String,Object>> list(Query q);
    long count(Query q);
    List<Map<String,Object>> feed(Long uid,String channel,List<Integer> scenes,int size,long offset);

    @Select("SELECT file_key FROM product_image WHERE product_id=#{id} ORDER BY sort_no")
    List<String> images(long id);

    @Select("""
        SELECT CAST(id AS CHAR) id, start_at AS startAt, end_at AS endAt, place
        FROM meetup_slot WHERE product_id=#{id} AND removed_at IS NULL AND start_at>NOW(3) ORDER BY start_at
        """)
    List<Map<String,Object>> slots(long id);

    @Select("""
        SELECT EXISTS(SELECT 1 FROM product_image i JOIN product p ON i.product_id=p.id
         WHERE i.file_key=#{key} AND p.trade_status='FREE' AND p.audit_status='NORMAL' AND p.pause_reason='NONE')
        """)
    boolean visibleImage(String key);

    @Insert("""
        INSERT INTO product_exposure(user_id,product_id,category_id,channel,position,shown_at,batch_no)
        SELECT #{uid},id,category_id,#{channel},#{position},NOW(3),#{batch}
        FROM product WHERE id=#{pid} AND trade_status='FREE' AND audit_status='NORMAL' AND pause_reason='NONE'
        ON DUPLICATE KEY UPDATE batch_no=product_exposure.batch_no
        """)
    int expose(Long uid,long pid,int position,String batch,String channel);

    @Select("""
        SELECT CAST(p.id AS CHAR) id,p.title,p.version,p.trade_status tradeStatus,
               p.audit_status auditStatus,a.nickname sellerName,o.status orderStatus
        FROM product p JOIN account a ON a.id=p.seller_id
        LEFT JOIN trade_order o ON o.active_product_id=p.id
        WHERE p.audit_status='NORMAL' ORDER BY p.id DESC LIMIT 20 OFFSET #{offset}
        """)
    List<Map<String,Object>> inspect(long offset);

    @Select("""
        SELECT CAST(p.id AS CHAR) id,p.title,p.version,p.trade_status tradeStatus,p.audit_status auditStatus,
               a.nickname sellerName,o.status orderStatus,p.description,p.price,p.condition_code conditionCode,
               p.area,p.edition,p.model,p.fault_text faultText,p.published_at publishedAt,c.name categoryName
        FROM product p JOIN account a ON a.id=p.seller_id JOIN category c ON c.id=p.category_id
        LEFT JOIN trade_order o ON o.active_product_id=p.id
        WHERE p.id=#{id} AND p.audit_status='NORMAL'
        """)
    Map<String,Object> inspection(long id);

    @Select("""
        SELECT EXISTS(SELECT 1 FROM product_image i JOIN product p ON p.id=i.product_id
            WHERE p.id=#{id} AND p.audit_status='NORMAL' AND i.file_key=#{key})
        """)
    boolean inspectionImage(long id,String key);

    @Update("UPDATE product SET audit_status='BLOCKED',version=version+1 WHERE id=#{id}")
    void block(long id);

    @Insert("""
        INSERT INTO product_audit(product_id,admin_id,product_version,action,result,reason,decided_at)
        VALUES(#{id},#{admin},#{version},'TAKEDOWN','BLOCKED',#{reason},NOW(3))
        """)
    void audit(long id,long admin,int version,String reason);

    @Select("SELECT reason FROM product_audit WHERE product_id=#{id} AND decided_at IS NOT NULL ORDER BY id DESC LIMIT 1")
    String latestOpinion(long id);

    // A booking release changes the product version too. Track seller edits per review round.
    @Insert("""
        INSERT INTO operation_log(actor_id,actor_type,target_type,target_id,action)
        SELECT #{uid},'USER','PRODUCT_AUDIT',id,'REVISE' FROM product_audit
        WHERE product_id=#{id} ORDER BY id DESC LIMIT 1
        """)
    int recordRevision(long uid,long id);

    @Select("""
        SELECT EXISTS(SELECT 1 FROM operation_log
          WHERE actor_id=#{uid} AND target_type='PRODUCT_AUDIT' AND action='REVISE'
            AND target_id=(SELECT MAX(id) FROM product_audit WHERE product_id=#{id}))
        """)
    boolean revised(long uid,long id);

    @Select("SELECT * FROM product WHERE id=#{id} FOR UPDATE")
    Map<String,Object> lock(long id);

    @Update("UPDATE product SET view_count=view_count+1 WHERE id=#{id}")
    void increment(long id);

    @Insert("INSERT INTO browse_history(user_id,product_id,category_id,viewed_at) VALUES(#{uid},#{id},#{category},NOW(3))")
    void viewed(long uid,long id,long category);

    @Insert("""
        INSERT INTO favorite(user_id,product_id,category_id,added_at)
        SELECT #{uid},#{id},#{category},NOW(3) FROM DUAL WHERE NOT EXISTS
        (SELECT 1 FROM favorite WHERE user_id=#{uid} AND active_product_id=#{id})
        """)
    void add(long uid,long id,long category);

    @Update("UPDATE favorite SET removed_at=NOW(3) WHERE user_id=#{uid} AND active_product_id=#{id}")
    void remove(long uid,long id);

    @Insert("""
        INSERT INTO product(seller_id,category_id,title,description,price,condition_code,area,edition,model,fault_text,published_at)
        VALUES(#{uid},#{p.categoryId},#{p.title},#{p.description},#{p.price},#{p.conditionCode},#{p.area},#{p.edition},#{p.model},#{p.faultText},NOW(3))
        """)
    void insert(long uid, Draft p);

    @Select("SELECT LAST_INSERT_ID()")
    long insertedId();

    @Update("""
        UPDATE product SET category_id=#{p.categoryId},title=#{p.title},description=#{p.description},price=#{p.price},
          condition_code=#{p.conditionCode},area=#{p.area},edition=#{p.edition},model=#{p.model},fault_text=#{p.faultText},version=version+1
        WHERE id=#{id}
        """)
    void update(long id,Draft p);

    @Delete("DELETE FROM product_image WHERE product_id=#{id}")
    void clearImages(long id);

    @Insert("INSERT INTO product_image(product_id,file_key,sort_no) VALUES(#{id},#{key},#{sort})")
    void image(long id,String key,int sort);

    @Update("UPDATE meetup_slot SET removed_at=NOW(3) WHERE product_id=#{id} AND removed_at IS NULL")
    void clearSlots(long id);

    @Insert("INSERT INTO meetup_slot(product_id,start_at,end_at,place) VALUES(#{id},#{slot.startAt},#{slot.endAt},#{slot.place})")
    void slot(long id,Slot slot);

    @Update("UPDATE product SET pause_reason=#{reason}, version=version+1 WHERE id=#{id}")
    void pause(long id,String reason);
}
