package com.hzx.market.mapper;

import java.util.*;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.*;

@Mapper
public interface CommunityMapper {
    // Until the scheduled notification runs, derive visibility from the same deadline as submission.
    String VISIBLE_BY = "r.invalidated_at IS NULL AND COALESCE(r.published_at,o.completed_at+INTERVAL 7 DAY)<=";
    String PUBLIC_REVIEW = VISIBLE_BY + "NOW(3)";
    String PUBLIC_REVIEW_AT = VISIBLE_BY + "COALESCE(#{cutoff},NOW(3))";

    @Select("SELECT order_id FROM dispute WHERE id=#{id}")
    Long orderId(long id);

    @Select("SELECT order_id orderId,handler_id handlerId,result,decision_reason decisionReason FROM dispute WHERE id=#{id} FOR UPDATE")
    Map<String,Object> lockCase(long id);

    @Select("SELECT id evidenceId,created_at createdAt FROM dispute_evidence WHERE id=LAST_INSERT_ID()")
    Map<String,Object> receipt();

    @Insert("""
        INSERT INTO notification(recipient_id,category,target_type,target_id,title,body,event_key)
        VALUES(#{uid},#{category},#{target},#{id},#{title},LEFT(#{body},500),#{key})
        """)
    void notice(long uid,String category,String target,long id,String title,String body,String key);

    @Insert("""
        INSERT INTO operation_log(actor_id,actor_type,target_type,target_id,action,reason)
        SELECT id,role,#{target},#{id},#{action},#{reason} FROM account WHERE id=#{uid}
        """)
    void log(long uid,String target,long id,String action,String reason);

    @Select("""
        SELECT d.id,d.order_id orderId,d.handler_id handlerId,d.applicant_id applicantId,d.reason,
        d.trigger_type triggerType,d.result,d.decision_reason decisionReason,d.decided_at decidedAt,
        o.buyer_id buyerId,o.seller_id sellerId,o.status,o.agreed_price agreedPrice,
        o.snapshot->>'$.title' title,o.buyer_confirmed_at buyerConfirmedAt,o.seller_confirmed_at sellerConfirmedAt
        FROM dispute d JOIN trade_order o ON o.id=d.order_id WHERE d.id=#{id}
        """)
    Map<String,Object> dispute(long id);

    @Select("""
        SELECT d.id,d.order_id orderId,d.handler_id handlerId,d.trigger_type triggerType,d.result,
        d.decision_reason decisionReason,o.snapshot->>'$.title' title,d.created_at createdAt
        FROM dispute d JOIN trade_order o ON o.id=d.order_id
        WHERE #{status} IS NULL OR (#{status}='OPEN' AND handler_id IS NULL)
        OR (#{status}='MINE' AND handler_id=#{uid} AND decided_at IS NULL)
        OR (#{status}='CLOSED' AND decided_at IS NOT NULL)
        ORDER BY decided_at IS NULL DESC,d.id DESC LIMIT 20 OFFSET #{offset}
        """)
    List<Map<String,Object>> disputes(long uid,String status,long offset);

    @Update("""
        UPDATE dispute SET handler_id=#{uid} WHERE id=#{id} AND handler_id IS NULL AND decided_at IS NULL
        """)
    int claim(long id,long uid);

    @Update("""
        UPDATE dispute SET result=#{result},decision_reason=#{reason},decided_at=NOW(3)
        WHERE id=#{id} AND handler_id=#{uid} AND decided_at IS NULL
        """)
    int decide(long id,long uid,String result,String reason);

    @Update("""
        UPDATE trade_order SET status=IF(#{complete},'COMPLETED','CANCELLED'),
        completed_at=IF(#{complete},NOW(3),NULL),completion_type=IF(#{complete},'RULING',NULL),
        cancelled_at=IF(#{complete},NULL,NOW(3)),cancel_source=IF(#{complete},NULL,'RULING'),
        cancel_reason=IF(#{complete},NULL,#{reason}) WHERE id=#{orderId} AND status='DISPUTED'
        """)
    int finish(long orderId,boolean complete,String reason);

    @Select("""
        SELECT e.id,e.author_id authorId,e.body,e.image_keys imageKeys,e.created_at createdAt
        FROM dispute_evidence e WHERE dispute_id=#{id} AND (#{uid} IS NULL OR author_id=#{uid})
        ORDER BY e.id LIMIT 20 OFFSET #{offset}
        """)
    List<Map<String,Object>> evidence(long id,Long uid,long offset);

    @Select("""
        SELECT EXISTS(SELECT 1 FROM dispute_evidence e JOIN dispute d ON d.id=e.dispute_id
        WHERE d.handler_id=#{uid} AND d.decided_at IS NULL AND JSON_CONTAINS(e.image_keys,JSON_QUOTE(#{key})))
        OR EXISTS(SELECT 1 FROM report_evidence e JOIN report r ON r.id=e.report_id WHERE r.status='PENDING' AND e.file_key=#{key})
        OR EXISTS(SELECT 1 FROM appeal WHERE status='PENDING' AND JSON_CONTAINS(image_keys,JSON_QUOTE(#{key})))
        OR EXISTS(SELECT 1 FROM product_image i JOIN product p ON p.id=i.product_id WHERE (p.audit_status='PENDING' OR EXISTS(SELECT 1 FROM report r WHERE r.product_id=p.id AND r.status='PENDING')) AND i.file_key=#{key})
        """)
    boolean canRead(long uid,String key);

    @Insert("""
        INSERT INTO review(order_id,author_id,recipient_id,recipient_role,stars,tags,body)
        SELECT id,#{uid},IF(buyer_id=#{uid},seller_id,buyer_id),IF(buyer_id=#{uid},'SELLER','BUYER'),#{stars},#{tags},#{body}
        FROM trade_order WHERE id=#{id} AND status='COMPLETED' AND completed_at>NOW(3)-INTERVAL 7 DAY
        """)
    int review(long id,long uid,int stars,String tags,String body);

    @Select("""
        SELECT id,author_id authorId,created_at submittedAt,published_at publishedAt FROM review WHERE order_id=#{id}
        """)
    List<Map<String,Object>> submitted(long id);

    @Update("""
        UPDATE review r JOIN trade_order o ON o.id=r.order_id
        SET r.published_at=LEAST(NOW(3),o.completed_at+INTERVAL 7 DAY)
        WHERE r.order_id=#{id} AND r.published_at IS NULL
        """)
    int publish(long id);

    @Select("""
        SELECT DISTINCT r.order_id FROM review r JOIN trade_order o ON o.id=r.order_id
        WHERE r.published_at IS NULL AND o.completed_at<=NOW(3)-INTERVAL 7 DAY LIMIT 100
        """)
    List<Long> due();

    @Select("SELECT EXISTS(SELECT 1 FROM trade_order WHERE id=#{id} AND completed_at<=NOW(3)-INTERVAL 7 DAY)")
    boolean expired(long id);

    @Select("""
        SELECT r.id,r.stars,r.tags,IF(text_hidden,NULL,body) body,r.recipient_role recipientRole,
        COALESCE(r.published_at,o.completed_at+INTERVAL 7 DAY) publishedAt,a.nickname,CONCAT('/api/files/',a.avatar_key) avatarUrl
        FROM review r JOIN trade_order o ON o.id=r.order_id JOIN account a ON a.id=r.author_id WHERE r.recipient_id=#{id}
        AND
        """ + PUBLIC_REVIEW_AT + """
         AND (#{role} IS NULL OR recipient_role=#{role})
        ORDER BY publishedAt DESC,r.id DESC LIMIT 20 OFFSET #{offset}
        """)
    List<Map<String,Object>> reviewsAt(long id,String role,long offset,LocalDateTime cutoff);

    default List<Map<String,Object>> reviews(long id,String role,long offset){
        return reviewsAt(id,role,offset,null);
    }

    @Select("""
        SELECT category,SUM(read_at IS NULL) unread,MAX(id) latest FROM notification WHERE recipient_id=#{uid} GROUP BY category
        """)
    List<Map<String,Object>> counts(long uid);

    @Select("""
        SELECT n.id,n.category,n.target_type targetType,n.target_id targetId,n.title,n.body,
               n.created_at createdAt,n.read_at readAt,o.snapshot->>'$.title' orderTitle
        FROM notification n LEFT JOIN trade_order o ON n.target_type='ORDER' AND o.id=n.target_id
            AND (o.buyer_id=#{uid} OR o.seller_id=#{uid})
        WHERE n.recipient_id=#{uid} AND n.id<=#{through} AND (#{category} IS NULL OR n.category=#{category})
        AND (NOT #{unread} OR n.read_at IS NULL) ORDER BY n.id DESC LIMIT 21 OFFSET #{offset}
        """)
    List<Map<String,Object>> notifications(long uid,String category,boolean unread,long through,long offset);

    @Update("""
        UPDATE notification SET read_at=NOW(3) WHERE recipient_id=#{uid} AND read_at IS NULL
        AND id<=#{through} AND (#{id} IS NULL OR id=#{id})
        """)
    int read(long uid,Long id,long through);

    @Select("""
        SELECT read_at FROM notification WHERE recipient_id=#{uid} AND id=#{id}
        """)
    LocalDateTime readAt(long uid,long id);
}
