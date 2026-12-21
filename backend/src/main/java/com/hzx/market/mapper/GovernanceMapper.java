package com.hzx.market.mapper;

import java.util.*;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.*;

@Mapper
public interface GovernanceMapper {
    @Select("SELECT EXISTS(SELECT 1 FROM penalty WHERE report_id=#{id})")
    boolean penalized(long id);

    @Select("""
        SELECT r.author_id authorId,r.recipient_id recipientId,r.order_id orderId
        FROM review r JOIN trade_order o ON o.id=r.order_id WHERE r.id=#{id} AND
        """ + CommunityMapper.PUBLIC_REVIEW)
    Map<String,Object> review(long id);

    @Insert("""
        INSERT INTO report(reporter_id,product_id,review_id,order_id,reported_user_id,type,description)
        VALUES(#{uid},#{pid},#{rid},#{oid},#{target},#{type},#{description})
        """)
    void report(long uid,Long pid,Long rid,Long oid,long target,String type,String description);

    @Insert("""
        INSERT INTO report_evidence(report_id,message_id) SELECT #{id},id FROM order_message WHERE id=#{mid} AND order_id=#{oid}
        """)
    int attach(long id,long oid,long mid);

    @Insert("""
        INSERT INTO report_evidence(report_id,file_key) VALUES(#{id},#{key})
        """)
    void picture(long id,String key);

    @Select("""
        SELECT r.id,r.type,r.description,r.created_at createdAt,r.handled_at handledAt,r.status,r.reason,r.result,r.product_id productId,
        r.reported_user_id userId,r.review_id reviewId,r.order_id orderId,a.nickname,
        IF(#{uid} IS NULL,p.title,NULL) title,IF(#{uid} IS NULL,p.version,NULL) version,
        IF(#{uid} IS NULL,p.description,NULL) productDescription,IF(#{uid} IS NULL,v.body,NULL) reviewBody,v.stars
        FROM report r JOIN account a ON a.id=r.reported_user_id LEFT JOIN product p ON p.id=r.product_id
        LEFT JOIN review v ON v.id=r.review_id
        WHERE (#{uid} IS NULL OR r.reporter_id=#{uid}) AND (#{id} IS NULL OR r.id=#{id})
        AND (#{status} IS NULL OR r.status=#{status}) AND (#{type} IS NULL OR r.type=#{type})
        ORDER BY r.id DESC LIMIT 20 OFFSET #{offset}
        """)
    List<Map<String,Object>> reports(Long uid,Long id,String status,String type,long offset);

    @Select("""
        SELECT e.file_key fileKey,m.body,m.created_at createdAt,a.nickname FROM report_evidence e
        LEFT JOIN order_message m ON m.id=e.message_id LEFT JOIN account a ON a.id=m.sender_id WHERE e.report_id=#{id}
        """)
    List<Map<String,Object>> proof(long id);

    @Update("""
        UPDATE report SET handler_id=#{uid},status='RESOLVED',result=#{result},reason=#{reason},handled_at=NOW(3)
        WHERE id=#{id} AND status='PENDING'
        """)
    int resolve(long uid,long id,String result,String reason);

    @Select("""
        SELECT reporter_id reporterId,reported_user_id userId,order_id orderId,product_id productId,review_id reviewId,result,status FROM report WHERE id=#{id}
        """)
    Map<String,Object> target(long id);

    @Update("""
        UPDATE review SET invalidated_at=IF(#{invalidate},NOW(3),NULL),text_hidden=1 WHERE id=#{id} AND invalidated_at IS NULL
        """)
    int moderate(long id,boolean invalidate);

    @Insert("""
        INSERT INTO penalty(user_id,report_id,admin_id,reason,original_type,current_type,original_days,starts_at,ends_at)
        VALUES(#{uid},#{report},#{admin},#{reason},#{type},#{type},#{days},NOW(3),DATE_ADD(NOW(3),INTERVAL #{days} DAY))
        """)
    void impose(long uid,long admin,Long report,String type,Integer days,String reason);

    @Select("""
        SELECT p.id,p.reason,p.starts_at startsAt,p.ends_at endsAt,p.original_type originalType,p.original_days originalDays,
        p.current_type currentType,p.revoked_at revokedAt,a.id appealId,a.status,a.opinion,a.decision,a.reason appealReason,
        a.created_at appealedAt,a.decided_at decidedAt,
        CASE WHEN p.revoked_at IS NOT NULL THEN 'REVOKED'
             WHEN p.current_type='WARNING' THEN 'WARNING'
             WHEN p.ends_at<=NOW(3) THEN 'EXPIRED' ELSE 'ACTIVE' END penaltyState
        FROM penalty p LEFT JOIN appeal a ON a.penalty_id=p.id
        WHERE p.user_id=#{uid} AND (#{id} IS NULL OR p.id=#{id}) ORDER BY p.id DESC LIMIT 20 OFFSET #{offset}
        """)
    List<Map<String,Object>> penalties(long uid,Long id,long offset);

    @Insert("""
        INSERT INTO appeal(penalty_id,reason,image_keys) VALUES(#{id},#{reason},#{keys})
        """)
    void appeal(long id,String reason,String keys);

    @Select("""
        SELECT a.id,a.penalty_id penaltyId,a.status,a.reason,a.opinion,a.decision,a.created_at createdAt,
        IF(a.status='PENDING',a.image_keys,NULL) imageKeys,p.user_id userId,p.original_type originalType,
        p.original_days originalDays,p.current_type currentType,p.reason penaltyReason,p.starts_at startsAt,p.ends_at endsAt
        FROM appeal a JOIN penalty p ON p.id=a.penalty_id WHERE (#{id} IS NULL OR a.id=#{id})
        AND (#{pid} IS NULL OR p.id=#{pid}) AND (#{status} IS NULL OR a.status=#{status})
        ORDER BY a.id DESC LIMIT 20 OFFSET #{offset}
        """)
    List<Map<String,Object>> appeals(Long id,Long pid,String status,long offset);

    @Update("""
        UPDATE appeal SET admin_id=#{uid},status='RESOLVED',decision=#{decision},opinion=#{opinion},decided_at=NOW(3)
        WHERE id=#{id} AND status='PENDING'
        """)
    int decide(long id,long uid,String decision,String opinion);

    @Update("""
        UPDATE penalty SET revoked_at=NOW(3) WHERE id=#{id}
        """)
    void revoke(long id);

    @Update("""
        UPDATE penalty SET current_type=#{type},ends_at=DATE_ADD(starts_at,INTERVAL #{days} DAY) WHERE id=#{id}
        """)
    void reduce(long id,String type,Integer days);

    @Select("""
        SELECT a.id,a.product_id productId,a.product_version productVersion,a.action,a.reason,a.result,a.created_at createdAt,
        p.version,p.title,p.description,p.price,p.fault_text faultText,p.audit_status auditStatus,p.seller_id sellerId
        FROM product_audit a JOIN product p ON p.id=a.product_id WHERE (#{id} IS NULL OR a.id=#{id})
        AND (#{productId} IS NULL OR a.product_id=#{productId}) AND (#{result} IS NULL OR a.result=#{result})
        ORDER BY a.id DESC LIMIT 20 OFFSET #{offset}
        """)
    List<Map<String,Object>> audits(Long id,Long productId,String result,long offset);

    @Insert("""
        INSERT INTO product_audit(product_id,product_version,action,result) VALUES(#{id},#{version},'RESUBMIT','PENDING')
        """)
    void submit(long id,int version);

    @Update("""
        UPDATE product_audit SET result=#{result},reason=#{reason},admin_id=#{uid},decided_at=NOW(3)
        WHERE id=#{id} AND product_version=#{version} AND result='PENDING'
        """)
    int check(long id,long uid,String result,String reason,int version);

    @Update("""
        UPDATE product SET audit_status=#{after},version=version+1 WHERE id=#{id} AND version=#{version}
        AND audit_status=#{before} AND trade_status='FREE'
        """)
    int auditState(long id,int version,String before,String after);

    @Select("""
        SELECT COUNT(IF(status='COMPLETED' AND ((#{from} IS NULL OR completed_at>=#{from}) AND (#{to} IS NULL OR completed_at<#{to})),1,NULL)) completedCount,
        COALESCE(SUM(IF(status='COMPLETED' AND ((#{from} IS NULL OR completed_at>=#{from}) AND (#{to} IS NULL OR completed_at<#{to})),agreed_price,0)),0) simulatedAmount,
        COUNT(IF(status='CANCELLED' AND ((#{from} IS NULL OR cancelled_at>=#{from}) AND (#{to} IS NULL OR cancelled_at<#{to})),1,NULL)) cancelledCount,
        (SELECT COUNT(*) FROM report WHERE status='PENDING') pendingReportCount FROM trade_order
        """)
    Map<String,Object> stats(LocalDateTime from,LocalDateTime to);

    @Select("""
        SELECT id,status,agreed_price agreedPrice,snapshot,completed_at completedAt,cancelled_at cancelledAt,
        completion_type completionType,cancel_reason cancelReason,created_at createdAt FROM trade_order
        WHERE (#{id} IS NULL OR id=#{id}) AND (#{status} IS NULL OR status=#{status})
        AND IF(#{field}='cancelledAt',((#{from} IS NULL OR cancelled_at>=#{from}) AND (#{to} IS NULL OR cancelled_at<#{to})),IF(#{field}='completedAt',((#{from} IS NULL OR completed_at>=#{from}) AND (#{to} IS NULL OR completed_at<#{to})),((#{from} IS NULL OR created_at>=#{from}) AND (#{to} IS NULL OR created_at<#{to}))))
        ORDER BY id DESC LIMIT 20 OFFSET #{offset}
        """)
    List<Map<String,Object>> orders(Long id,String status,String field,LocalDateTime from,LocalDateTime to,long offset);

    @Select("""
        SELECT actor_type actorType,action,from_state fromState,to_state toState,created_at createdAt FROM operation_log WHERE order_id=#{id} ORDER BY id
        """)
    List<Map<String,Object>> logs(long id);
}
