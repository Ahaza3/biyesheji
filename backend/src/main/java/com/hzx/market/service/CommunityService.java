package com.hzx.market.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hzx.market.mapper.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;
import static com.hzx.market.common.Api.*;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class CommunityService {
    private final CommunityMapper db;
    private final TradeService trade;
    private final TradeMapper orders;
    private final AccountService accounts;
    private final ImageStore images;
    private final ObjectMapper json;

    public CommunityService(CommunityMapper db,TradeService trade,TradeMapper orders,ImageStore images,ObjectMapper json,AccountService accounts){
        this.accounts=accounts;
        this.db=db;
        this.trade=trade;
        this.orders=orders;
        this.images=images;
        this.json=json;
    }

    public record Proof(String body,List<String> imageKeys) {}
    public record Review(int stars,List<String> tags,String body) {}

    public static long offset(int page){
        if(page<1) throw error(400,"INVALID_PAGE","页码无效");
        return (page-1L)*20;
    }
    static Failure denied(){return error(403,"FORBIDDEN","当前无权查看或处理该记录");}
    static Failure changed(){return error(409,"STATE_CHANGED","记录已更新，请刷新后重试");}
    static long num(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
    static boolean same(Map<String,Object> row,String key,long uid){return row.get(key)!=null && num(row,key)==uid;}

    String encode(List<String> values){
        try{return json.writeValueAsString(values);}
        catch(java.io.IOException ex){throw new IllegalStateException(ex);}
    }

    List<String> files(long uid,String purpose,List<String> keys){
        if(keys==null)return List.of();
        for(String key:keys){
            if(key==null)throw error(400,"BAD_IMAGE","凭证无效");
            ImageStore.checkOwner(uid,purpose,key);
            images.find(key);
        }
        return keys;
    }

    public Object summary(long uid,long id,boolean admin){
        var d=db.dispute(id);
        if(d==null)throw denied();
        if(admin){
            trade.requireAdmin(uid);
            if(!same(d,"handlerId",uid)||d.get("result")!=null)d.remove("reason");
        }else{
            if(!same(d,"buyerId",uid)&&!same(d,"sellerId",uid))throw denied();
            if(!same(d,"applicantId",uid))d.remove("reason");
            d.remove("handlerId");
        }
        return d;
    }

    private long order(long id){
        Long oid=db.orderId(id);
        if(oid==null)throw denied();
        return oid;
    }

    public Object evidence(long uid,long id,boolean admin,int page){
        if(admin)handler(uid,id);
        else summary(uid,id,false);
        return db.evidence(id,admin?null:uid,offset(page));
    }

    public Object append(long uid,long id,Proof p){
        var o=trade.lock(order(id),uid);
        if(!"DISPUTED".equals(o.status()))throw changed();
        var keys=files(uid,"DISPUTE",p.imageKeys());
        String body=p.body()==null?"":p.body().strip();
        if(body.isEmpty()&&keys.isEmpty() || body.length()>5000)
            throw error(400,"INVALID_PROOF","请提交图片或不超过 5000 字的说明");
        orders.evidence(o.id(),uid,body,encode(keys));
        var receipt=db.receipt();
        db.log(uid,"DISPUTE",id,"EVIDENCE",null);
        return receipt;
    }

    public Object claim(long uid,long id){
        trade.requireAdmin(uid);
        if(db.claim(id,uid)!=1)throw changed();
        db.log(uid,"DISPUTE",id,"CLAIM",null);
        return summary(uid,id,true);
    }

    private long handler(long uid,long id){
        trade.requireAdmin(uid);
        var d=db.lockCase(id);
        if(d==null || !same(d,"handlerId",uid)||d.get("result")!=null)throw denied();
        return num(d,"orderId");
    }

    public Object messages(long uid,long id,long after){
        return trade.messagePage(handler(uid,id),after,uid);
    }

    public Object decide(long uid,long id,String result,String input){
        trade.requireAdmin(uid);
        String reason=required(input,2000,"裁定理由");
        boolean complete="COMPLETE".equals(result);
        if(!complete&&!"CANCEL".equals(result))throw error(400,"INVALID_RESULT","请选择裁定结果");
        var o=trade.lock(order(id),null);
        var d=db.lockCase(id);
        if(!same(d,"handlerId",uid))throw denied();
        if(d.get("result")==null){
            if(db.decide(id,uid,result,reason)!=1 || db.finish(o.id(),complete,reason)!=1)throw changed();
            trade.release(o,complete?"SOLD":"FREE",complete?"NONE":"RULING");
            if(complete)orders.settle(o.id());
            trade.event(uid,o,"DISPUTED",complete?"COMPLETED":"CANCELLED",complete?"裁定成交并模拟结算":"裁定取消，商品暂停预约",reason);
        }else if(!result.equals(d.get("result"))||!reason.equals(d.get("decisionReason")))throw changed();
        return summary(uid,id,true);
    }

    // Use one snapshot for moderation changes and one database time for the seven-day boundary.
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Map<String,Object> reviewPage(long id,String role,int page){
        if(role!=null&&!Set.of("BUYER","SELLER").contains(role))
            throw error(400,"INVALID_ROLE","请选择买家或卖家身份");
        long start=offset(page);
        var cutoff=orders.now();
        var credit=accounts.creditAt(id,cutoff);
        long total=num(credit.get(role==null?"overall":role.toLowerCase(Locale.ROOT)),"count");
        var items=db.reviewsAt(id,role,start,cutoff);
        return Map.of("credit",credit,"items",items,"hasMore",start+items.size()<total);
    }

    public Object review(long uid,long id,Review r){
        var o=trade.lock(id,uid);
        List<String> tags=r.tags()==null?List.of():r.tags();
        if(r.stars()<1||r.stars()>5||tags.size()>10||r.body()!=null&&r.body().length()>2000)
            throw error(400,"INVALID_REVIEW","请填写 1 至 5 星及有效评价");
        tags.forEach(tag->required(tag,30,"标签"));
        var rows=db.submitted(id);
        if(rows.stream().anyMatch(row->same(row,"authorId",uid))||db.review(id,uid,r.stars(),encode(tags),r.body())!=1)
            throw changed();
        long other=uid==o.buyerId()?o.sellerId():o.buyerId();
        if(rows.isEmpty())db.notice(other,"INTERACTION","ORDER",id,"邀请互评","双方提交或成交满七天后公开","INVITE:"+id);
        else publish(o);
        var receipt=db.submitted(id).stream().filter(row->same(row,"authorId",uid)).findFirst().orElseThrow();
        receipt.put("reviewId",receipt.get("id"));
        return receipt;
    }

    private void publish(TradeMapper.Order o){
        if(db.publish(o.id())>0)
            for(long uid:new long[]{o.buyerId(),o.sellerId()})
                db.notice(uid,"INTERACTION","ORDER",o.id(),"订单评价已公开","可查看公开评价与信用","PUBLIC:"+o.id());
    }

    public void publishDue(long id){
        var order=trade.lock(id,null);
        if(db.expired(id))publish(order);
    }

    public Map<String,Object> counts(long uid){
        Map<String,Object> data=new HashMap<>();
        Map<String,Long> categories=new HashMap<>();
        for(String category:List.of("TRADE","INTERACTION","AUDIT","SYSTEM"))categories.put(category,0L);
        long through=0,total=0;
        for(var row:db.counts(uid)){
            categories.put((String)row.get("category"),num(row,"unread"));
            through=Math.max(through,num(row,"latest"));
            total+=num(row,"unread");
        }
        data.put("byCategory",categories);
        data.put("throughId",through);
        data.put("total",total);
        return data;
    }

    public Object notifications(long uid,String category,boolean unread,int page){
        var result=counts(uid);
        var rows=db.notifications(uid,category,unread,num(result,"throughId"),offset(page));
        result.put("hasMore",rows.size()>20);
        result.put("items",rows.stream().limit(20).toList());
        return result;
    }

    public Object read(long uid,Long id,long through){
        int updated=db.read(uid,id,through);
        var result=counts(uid);
        result.put("updatedCount",updated);
        result.put("unreadCount",result.get("total"));
        if(id!=null){
            var time=db.readAt(uid,id);
            if(time==null)throw denied();
            result.put("readAt",time);
        }
        return result;
    }
}
