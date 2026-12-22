package com.hzx.market.mapper;

import java.util.*;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.*;

@Mapper
public interface TradeMapper {
    record Order(long id,long productId,long slotId,long buyerId,long sellerId,String status,
                 LocalDateTime buyerConfirmedAt,LocalDateTime sellerConfirmedAt,LocalDateTime dueAt) {}
    record Prior(long id,long productId,long slotId,int version) {}

    @Select("SELECT id FROM trade_order WHERE active_product_id=#{pid} FOR UPDATE")
    Long active(long pid);

    @Select("""
        SELECT EXISTS(SELECT 1 FROM trade_order
          WHERE id=#{orderId} AND (buyer_id=#{uid} OR seller_id=#{uid})
          AND JSON_CONTAINS(snapshot,JSON_QUOTE(#{key}),'$.images'))
        """)
    boolean snapshotAccess(long orderId,long uid,String key);

    @Select("SELECT seller_id FROM product WHERE id=#{id}")
    Long seller(long id);

    @Select("""
        SELECT id,product_id,slot_id,CAST(snapshot->>'$.version' AS SIGNED) version
        FROM trade_order WHERE buyer_id=#{uid} AND request_no=#{request}
        """)
    Prior previous(long uid,String request);

    @Update("""
        UPDATE product SET trade_status='RESERVED',version=version+1
        WHERE id=#{pid} AND seller_id=#{seller} AND version=#{version}
        AND trade_status='FREE' AND audit_status='NORMAL' AND pause_reason='NONE'
        """)
    int reserve(long pid,long seller,int version);

    @Insert("""
        INSERT INTO trade_order(product_id,slot_id,buyer_id,seller_id,request_no,agreed_price,
                                snapshot,start_at,end_at,due_at)
        SELECT p.id,s.id,#{buyer},p.seller_id,#{request},p.price,
            JSON_OBJECT('version',p.version-1,'title',p.title,'description',p.description,
              'conditionCode',p.condition_code,'place',s.place,'categoryId',CAST(p.category_id AS CHAR),
              'edition',p.edition,'model',p.model,'faultText',p.fault_text,'images',CAST(#{images} AS JSON)),
            s.start_at,s.end_at,DATE_ADD(s.end_at,INTERVAL 2 HOUR)
        FROM product p JOIN meetup_slot s ON p.id=s.product_id
        WHERE p.id=#{pid} AND s.id=#{sid} AND s.removed_at IS NULL AND s.start_at>#{accepted}
        """)
    int create(long pid,long sid,long buyer,String request,String images,LocalDateTime accepted);

    @Select("SELECT product_id FROM trade_order WHERE id=#{id}")
    Long product(long id);

    @Select("""
        SELECT id,product_id,slot_id,buyer_id,seller_id,status,buyer_confirmed_at,seller_confirmed_at,due_at
        FROM trade_order WHERE id=#{id} FOR UPDATE
        """)
    Order lock(long id);

    @Select("""
        SELECT CAST(o.id AS CHAR) orderId,CAST(o.product_id AS CHAR) productId,o.status,
          CAST(a.id AS CHAR) counterpartyId, CONCAT('/api/files/',a.avatar_key) counterpartyAvatar,
          IF(o.buyer_id=#{uid},'BUYER','SELLER') myRole,a.nickname counterparty,
          CAST(o.agreed_price AS CHAR) agreedPrice,o.snapshot,o.start_at startAt,o.end_at endAt,
          o.buyer_confirmed_at buyerConfirmedAt,o.seller_confirmed_at sellerConfirmedAt,
          o.due_at dueAt,o.cancel_source cancelSource, d.trigger_type triggerType,
          IF(d.applicant_id=#{uid},d.reason,NULL) myDisputeReason,
          d.decision_reason decisionReason,
          o.completed_at+INTERVAL 7 DAY reviewDeadline, CAST(own.id AS CHAR) myReviewId,own.created_at reviewSubmittedAt,
          (o.completed_at>NOW(3)-INTERVAL 7 DAY AND own.id IS NULL) canReview,
          (o.due_at<=NOW(3)) deadlineReached,
          CAST(r.id AS CHAR) receivedReviewId,r.stars receivedStars,r.tags receivedTags,
          IF(r.text_hidden,NULL,r.body) receivedBody,
          o.cancel_reason cancelReason,o.completed_at completedAt,
          o.cancelled_at cancelledAt,o.completion_type completionType, CAST(d.id AS CHAR) disputeId
        FROM trade_order o JOIN account a ON a.id=IF(o.buyer_id=#{uid},o.seller_id,o.buyer_id)
        LEFT JOIN dispute d ON d.order_id=o.id
        LEFT JOIN review own ON own.order_id=o.id AND own.author_id=#{uid}
        LEFT JOIN review r ON r.order_id=o.id AND r.recipient_id=#{uid} AND
        """ + CommunityMapper.PUBLIC_REVIEW + """

        WHERE (o.buyer_id=#{uid} OR o.seller_id=#{uid})
        AND (#{role} IS NULL OR (#{role}='BUYER' AND o.buyer_id=#{uid}) OR (#{role}='SELLER' AND o.seller_id=#{uid}))
        AND (#{status} IS NULL OR o.status=#{status}) AND (#{id} IS NULL OR o.id=#{id})
        ORDER BY o.id DESC LIMIT #{size} OFFSET #{offset}
        """)
    List<Map<String,Object>> list(long uid,Long id,int size,long offset,String role,String status);

    @Select("""
        SELECT COUNT(*) FROM trade_order o WHERE (o.buyer_id=#{uid} OR o.seller_id=#{uid})
        AND (#{role} IS NULL OR (#{role}='BUYER' AND o.buyer_id=#{uid}) OR (#{role}='SELLER' AND o.seller_id=#{uid}))
        AND (#{status} IS NULL OR o.status=#{status})
        """)
    long count(long uid,String role,String status);

    @Update("""
        UPDATE trade_order SET status='CANCELLED',cancel_source=#{source},cancel_reason=#{reason},
              cancelled_at=NOW(3),due_at=NULL WHERE id=#{id} AND status='WAITING'
        """)
    int cancel(long id,String source,String reason);

    @Update("UPDATE meetup_slot SET removed_at=NOW(3) WHERE id=#{id}")
    void removeSlot(long id);

    @Update("""
        UPDATE product SET trade_status=#{next},pause_reason=#{pause},version=version+1
        WHERE id=#{pid} AND trade_status='RESERVED' AND NOT EXISTS
        (SELECT 1 FROM trade_order WHERE active_product_id=#{pid})
        """)
    int release(long pid,String next,String pause);

    @Update("""
        UPDATE trade_order SET buyer_confirmed_at=IF(buyer_id=#{uid},NOW(3),buyer_confirmed_at),
          seller_confirmed_at=IF(seller_id=#{uid},NOW(3),seller_confirmed_at),
          due_at=IF(#{finish},NULL,DATE_ADD(GREATEST(end_at,NOW(3)),INTERVAL 24 HOUR)),
          status=IF(#{finish},'COMPLETED','ONE_CONFIRMED'),
          completed_at=IF(#{finish},NOW(3),NULL),completion_type=IF(#{finish},'BOTH',NULL)
        WHERE id=#{id}
        """)
    void confirm(long id,long uid,boolean finish);

    @Insert("""
        INSERT INTO settlement(order_id,amount,settled_at,source)
        SELECT id,agreed_price,completed_at,completion_type FROM trade_order WHERE id=#{id}
        """)
    void settle(long id);

    @Update("UPDATE trade_order SET status='DISPUTED',due_at=NULL WHERE id=#{id}")
    void freeze(long id);

    @Insert("INSERT INTO dispute(order_id,applicant_id,trigger_type,reason) VALUES(#{id},#{uid},#{trigger},#{reason})")
    void dispute(long id,Long uid,String trigger,String reason);

    @Insert("""
        INSERT INTO dispute_evidence(dispute_id,author_id,body,image_keys)
        SELECT id,#{uid},#{body},#{images} FROM dispute WHERE order_id=#{id}
        """)
    void evidence(long id,long uid,String body,String images);

    @Insert("""
        INSERT INTO operation_log(actor_id,actor_type,target_type,target_id,order_id,action,from_state,to_state,reason)
        VALUES(#{uid},IF(#{uid} IS NULL,'SYSTEM',(SELECT role FROM account WHERE id=#{uid})),'ORDER',#{id},#{id},#{action},#{before},#{after},#{reason})
        """)
    void log(Long uid,long id,String action,String before,String after,String reason);

    @Insert("""
        INSERT INTO notification(recipient_id,category,event_key,title,body,target_type,target_id)
        VALUES(#{uid},IF(#{key} LIKE 'MESSAGE:%','INTERACTION','TRADE'),#{key},#{title},'请进入订单详情查看','ORDER',#{id})
        """)
    void notifyUser(long uid,long id,String key,String title);

    @Select("""
        SELECT id FROM trade_order WHERE status IN ('WAITING','ONE_CONFIRMED')
        AND due_at<=NOW(3) ORDER BY due_at LIMIT 100
        """)
    List<Long> due();

    @Select("SELECT NOW(3)")
    LocalDateTime now();

    @Insert("INSERT INTO order_message(order_id,sender_id,body) VALUES(#{id},#{uid},#{body})")
    void send(long id,long uid,String body);

    @Select("""
        SELECT CAST(m.id AS CHAR) id,a.nickname,CONCAT('/api/files/',a.avatar_key) avatarUrl,m.body,m.created_at createdAt,
               m.sender_id=#{viewer} AS mine
        FROM order_message m JOIN account a ON a.id=m.sender_id
        WHERE m.order_id=#{id} AND m.id>#{after} ORDER BY m.id LIMIT 101
        """)
    List<Map<String,Object>> messages(long id,long after,long viewer);
}
