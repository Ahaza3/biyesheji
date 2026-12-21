package com.hzx.market.service;

import com.hzx.market.mapper.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;
import static com.hzx.market.common.Api.*;
import static com.hzx.market.service.CommunityService.*;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class GovernanceService {
    private final GovernanceMapper db;
    private final CommunityMapper events;
    private final ProductMapper products;
    private final AccountMapper accounts;
    private final AccountService users;
    private final TradeService trade;
    private final CommunityService media;

    public GovernanceService(GovernanceMapper db,CommunityMapper events,ProductMapper products,AccountMapper accounts,
                             AccountService users,TradeService trade,CommunityService media){
        this.db=db;
        this.events=events;
        this.products=products;
        this.accounts=accounts;
        this.users=users;
        this.trade=trade;
        this.media=media;
    }

    public record Report(String type,String description,Long productId,Long reviewId,Long reportedUserId,
                         Long orderId,List<Long> messageIds,List<String> imageKeys){}
    public record Penalty(long userId,Long reportId,String type,Integer days,String reason){}
    public record Appeal(String reason,List<String> imageKeys){}
    public record Decision(String result,String reason,Integer productVersion,String decision,String opinion,String type,Integer days){}

    public static Map<String,Object> one(List<Map<String,Object>> rows){
        if(rows.isEmpty())throw denied();
        return rows.get(0);
    }

    private static Failure invalid(){return error(400,"INVALID_INPUT","请核对处理对象、选项和期限");}

    public Object report(long uid,Report r){
        String desc=required(r.description(),2000,"举报说明");
        String type=required(r.type(),32,"举报类型");
        if(!"USER".equals(users.profile(uid).get("role")))throw denied();
        Long oid=r.orderId();
        long target;
        if(r.productId()!=null){
            if(r.reviewId()!=null||!Set.of("PRODUCT","FALSE").contains(type))throw invalid();
            var p=products.lock(r.productId());
            if(p==null || !"NORMAL".equals(p.get("audit_status")))throw denied();
            target=num(p,"seller_id");
            if(oid==null&&(!"FREE".equals(p.get("trade_status"))||!"NONE".equals(p.get("pause_reason"))))throw denied();
        }else if(r.reviewId()!=null){
            var v=db.review(r.reviewId());
            if(v==null||!same(v,"recipientId",uid)||oid!=null&&!same(v,"orderId",oid))throw denied();
            oid=num(v,"orderId");
            target=num(v,"authorId");
            if(!Set.of("MALICIOUS","ABUSE","THREAT","HARASS").contains(type))throw invalid();
        }else{
            if(r.reportedUserId()==null||!Set.of("ABUSE","THREAT","HARASS").contains(type))throw invalid();
            target=r.reportedUserId();
            if(!"USER".equals(users.profile(target).get("role")))throw denied();
        }
        if(uid==target||r.reportedUserId()!=null&&target!=r.reportedUserId())throw denied();
        if(oid!=null){
            var o=trade.detail(uid,oid);
            if(!String.valueOf(target).equals(o.get("counterpartyId"))||
               r.productId()!=null&&!r.productId().toString().equals(o.get("productId")))throw denied();
        }
        var keys=media.files(uid,"REPORT",r.imageKeys());
        var messages=r.messageIds()==null?Set.<Long>of():new HashSet<>(r.messageIds());
        if(keys.isEmpty()&&messages.isEmpty()&&Set.of("MALICIOUS","THREAT","HARASS").contains(type))
            throw error(400,"PROOF_REQUIRED","请上传图片或选择对应订单留言");
        db.report(uid,r.productId(),r.reviewId(),oid,target,type,desc);
        long id=products.insertedId();
        for(Long mid:messages)if(oid==null||mid==null||db.attach(id,oid,mid)!=1)throw invalid();
        for(String key:keys)db.picture(id,key);
        return Map.of("reportId",id,"status","PENDING");
    }

    public Object reportDetail(Long uid,long id){
        var row=one(db.reports(uid,id,null,null,0));
        if(uid==null){
            row.put("penalized",db.penalized(id));
            if(row.get("productId")!=null && "PENDING".equals(row.get("status")))
                row.put("images",products.images(num(row,"productId")));
        }
        if("PENDING".equals(row.get("status")))row.put("proof",db.proof(id));
        return row;
    }

    public Object resolve(long uid,long id,Decision d){
        trade.requireAdmin(uid);
        String reason=required(d.reason(),2000,"审核理由");
        String result=required(d.result(),32,"处理结果");
        if(db.resolve(uid,id,result,reason)!=1)throw changed();
        var r=db.target(id);
        switch(result){
            case "KEEP" -> {}
            case "TAKEDOWN" -> {
                if(r.get("productId")==null||d.productVersion()==null)throw invalid();
                trade.takedown(uid,num(r,"productId"),d.productVersion(),reason);
            }
            case "HIDE","INVALIDATE" -> {
                if(r.get("reviewId")==null)throw invalid();
                if(db.moderate(num(r,"reviewId"),result.equals("INVALIDATE"))!=1)throw changed();
                events.notice(num(r,"userId"),"AUDIT","ORDER",num(r,"orderId"),result.equals("HIDE")?"评价文字已隐藏":"评价已作废",reason,"MODERATE:"+id);
            }
            case "VIOLATION" -> {if(r.get("productId")!=null||r.get("reviewId")!=null)throw invalid();}
            default -> throw invalid();
        }
        events.log(uid,"REPORT",id,result,reason);
        events.notice(num(r,"reporterId"),"AUDIT","REPORT",id,"举报已处理",reason,"REPORT:"+id);
        return r;
    }

    private int weight(String type,Integer days){
        if("WARNING".equals(type)&&days==null)return 0;
        if("PERMANENT".equals(type)&&days==null)return 100;
        if("TEMP".equals(type)&&days!=null&&Set.of(3,7,30).contains(days))return days;
        throw invalid();
    }

    public Object impose(long uid,Penalty p){
        trade.requireAdmin(uid);
        String reason=required(p.reason(),2000,"处罚理由");
        weight(p.type(),p.days());
        accounts.lock(p.userId());
        if(!"USER".equals(users.profile(p.userId()).get("role")))throw denied();
        if(p.reportId()!=null){
            var r=db.target(p.reportId());
            if(r==null||!same(r,"userId",p.userId())||!"RESOLVED".equals(r.get("status"))||
               "KEEP".equals(r.get("result"))||db.penalized(p.reportId()))throw invalid();
        }
        db.impose(p.userId(),uid,p.reportId(),p.type(),p.days(),reason);
        long id=products.insertedId();
        events.log(uid,"PENALTY",id,p.type(),reason);
        events.notice(p.userId(),"AUDIT","PENALTY",id,"收到处罚决定",reason,"PENALTY:"+id);
        var receipt=one(db.penalties(p.userId(),id,0));
        receipt.put("penaltyId",id);
        return receipt;
    }

    public Object appeal(long uid,long id,Appeal a){
        accounts.lock(uid);
        var p=one(db.penalties(uid,id,0));
        if(p.get("appealId")!=null)throw changed();
        db.appeal(id,required(a.reason(),2000,"申诉理由"),media.encode(media.files(uid,"APPEAL",a.imageKeys())));
        long appeal=products.insertedId();
        events.log(uid,"PENALTY",id,"APPEAL",a.reason());
        return Map.of("appealId",appeal,"status","PENDING");
    }

    public Object decideAppeal(long uid,long id,Decision d){
        trade.requireAdmin(uid);
        String opinion=required(d.opinion(),2000,"审核意见");
        String decision=required(d.decision(),32,"申诉决定");
        var a=one(db.appeals(id,null,null,0));
        long target=num(a,"userId"),pid=num(a,"penaltyId");
        accounts.lock(target);
        if(db.decide(id,uid,decision,opinion)!=1)throw changed();
        switch(decision){
            case "UPHOLD" -> {}
            case "REVOKE" -> db.revoke(pid);
            case "REDUCE" -> {
                if(weight(d.type(),d.days())>=weight((String)a.get("originalType"),(Integer)a.get("originalDays")))
                    throw error(400,"INVALID_REDUCTION","请选择更轻的处罚");
                db.reduce(pid,d.type(),d.days());
            }
            default -> throw invalid();
        }
        events.log(uid,"PENALTY",pid,decision,opinion);
        events.notice(target,"AUDIT","PENALTY",pid,"申诉已处理",opinion,"APPEAL:"+id);
        return Map.of("penalty",one(db.penalties(target,pid,0)),"tradeRestricted",users.profile(target).get("tradeRestricted"));
    }

    public Object submit(long uid,long id,Integer version){
        if(version==null)throw invalid();
        var p=products.lock(id);
        if(p==null||!same(p,"seller_id",uid))throw denied();
        if(!products.revised(uid,id)||db.auditState(id,version,"BLOCKED","PENDING")!=1)
            throw error(409,"REVISION_REQUIRED","请先修改违规商品并保存，再提交最新版本");
        db.submit(id,version+1);
        return Map.of("version",version+1,"auditStatus","PENDING");
    }

    public Object audit(long uid,long id,Decision d){
        trade.requireAdmin(uid);
        String reason=required(d.reason(),2000,"复核意见");
        var a=one(db.audits(id,null,null,0));
        long pid=num(a,"productId");
        boolean pass="APPROVE".equals(d.result());
        if(!pass&&!"REJECT".equals(d.result())||d.productVersion()==null)throw invalid();
        int version=d.productVersion();
        String status=pass?"NORMAL":"BLOCKED";
        if(db.auditState(pid,version,"PENDING",status)!=1||db.check(id,uid,d.result(),reason,version)!=1)throw changed();
        events.notice(num(a,"sellerId"),"AUDIT","PRODUCT",pid,pass?"商品复核通过":"商品复核未通过",reason,"AUDIT:"+id);
        return Map.of("auditStatus",status,"version",version+1);
    }
}
