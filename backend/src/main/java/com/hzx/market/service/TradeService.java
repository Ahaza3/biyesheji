package com.hzx.market.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hzx.market.mapper.*;
import com.hzx.market.mapper.TradeMapper.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;
import static com.hzx.market.common.Api.*;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class TradeService {
    private final TradeMapper trades;
    private final CommunityMapper events;
    private final ProductMapper products;
    private final AccountMapper accounts;
    private final AccountService users;
    private final ImageStore images;
    private final ObjectMapper json;

    public TradeService(TradeMapper trades, ProductMapper products, AccountMapper accounts,
                        AccountService users, ImageStore images, ObjectMapper json,CommunityMapper events) {
        this.events=events;
        this.trades=trades;
        this.products=products;
        this.accounts=accounts;
        this.users=users;
        this.images=images;
        this.json=json;
    }

    public record Booking(long productId,long slotId,int version,String requestNo) {}
    public record BookingResult(Map<String,Object> order,boolean created) {}
    public record Action(String reason,String sellerAction,List<String> imageKeys) {}

    private String encode(List<String> keys) {
        try {return json.writeValueAsString(keys);}
        catch(JsonProcessingException e){throw new IllegalStateException(e);}
    }

    private void eligible(long id) {
        var profile=users.profile(id);
        if(!Boolean.TRUE.equals(profile.get("verified")) || !"USER".equals(profile.get("role")))
            throw error(403,"VERIFY_REQUIRED","请先认证校园身份");
        if(Boolean.TRUE.equals(profile.get("tradeRestricted")))
            throw error(403,"TRADE_RESTRICTED","当前交易受限");
    }

    private TradeMapper.Prior previous(long buyer,Booking input,String request){
        var prior=trades.previous(buyer,request);
        if(prior!=null && (prior.productId()!=input.productId() || prior.slotId()!=input.slotId() || prior.version()!=input.version()))
            throw error(409,"REQUEST_CONFLICT","同一请求号不能更换预约内容");
        return prior;
    }

    public Map<String,Object> lookupBooking(long buyer,Booking input){
        String request=required(input.requestNo(),64,"请求编号");
        // Wait for a booking holding this buyer's lock. Never reserve a product during recovery.
        accounts.lock(buyer);
        var prior=previous(buyer,input,request);
        if(prior==null)return Map.of("found",false);
        return Map.of("found",true,"orderId",String.valueOf(prior.id()));
    }

    public Map<String,Object> book(long buyer,Booking input) {
        return submitBooking(buyer,input).order();
    }

    public BookingResult submitBooking(long buyer,Booking input) {
        var accepted=trades.now();
        String request=required(input.requestNo(),64,"请求编号");
        long pid=input.productId();
        Long seller=trades.seller(pid);
        if(seller==null) throw unavailable();
        if(seller==buyer) throw error(403,"SELF_PURCHASE","不能预约自己的商品");
        // Serialize eligibility changes before locking the single shared product.
        accounts.lock(Math.min(seller,buyer));
        accounts.lock(Math.max(seller,buyer));
        var prior=previous(buyer,input,request);
        if(prior!=null)return new BookingResult(detail(buyer,prior.id()),false);
        eligible(buyer);
        eligible(seller);
        if(trades.reserve(pid,seller,input.version())!=1)
            throw error(409,"PRODUCT_CHANGED","商品已更新或已被预约，请刷新");
        if(trades.create(pid,input.slotId(),buyer,request,encode(products.images(pid)),accepted)!=1)
            throw error(409,"SLOT_CLOSED","时段已截止或不属于该商品");
        long id=products.insertedId();
        event(buyer,trades.lock(id),null,"WAITING","预约成功",null);
        return new BookingResult(detail(buyer,id),true);
    }

    void event(Long actor,Order order,String before,String after,String title,String reason) {
        long id=order.id();
        trades.log(actor,id,after,before,after,reason);
        String key="ORDER:"+id+":"+after;
        trades.notifyUser(order.buyerId(),id,key,title);
        trades.notifyUser(order.sellerId(),id,key,title);
    }

    private static Failure unavailable() {return error(404,"UNAVAILABLE","当前无法查看该内容");}

    private Map<String,Object> decode(Map<String,Object> row) {
        row=new HashMap<>(row);
        try {row.put("snapshot",json.readTree(row.get("snapshot").toString()));}
        catch(JsonProcessingException e){throw new IllegalStateException(e);}
        var actions=new ArrayList<String>();
        if(!flag(row.get("deadlineReached"))){
            switch((String)row.get("status")){
                case "WAITING" -> actions.addAll(List.of("MESSAGE","CONFIRM","CANCEL"));
                case "ONE_CONFIRMED" -> {
                    actions.addAll(List.of("MESSAGE","DISPUTE"));
                    String field="BUYER".equals(row.get("myRole"))?"buyerConfirmedAt":"sellerConfirmedAt";
                    if(row.get(field)==null)actions.add("CONFIRM");
                }
                case "DISPUTED" -> actions.add("EVIDENCE");
                case "COMPLETED" -> {
                    if(flag(row.get("canReview")))actions.add("REVIEW");
                    if(row.get("receivedReviewId")!=null)actions.add("REPORT_REVIEW");
                }
            }
        }
        row.put("allowedActions",actions);
        return row;
    }

    private static boolean flag(Object value){
        return Boolean.TRUE.equals(value)||value instanceof Number n && n.intValue()!=0;
    }

    public Map<String,Object> detail(long uid,long id) {
        var rows=trades.list(uid,id,1,0,null,null);
        if(rows.isEmpty()) throw unavailable();
        return decode(rows.get(0));
    }

    public Object list(long uid,int page,int size,String role,String status) {
        if((role!=null && !Set.of("BUYER","SELLER").contains(role)) ||
           (status!=null && !Set.of("WAITING","ONE_CONFIRMED","DISPUTED","CANCELLED","COMPLETED").contains(status)))
            throw error(400,"VALIDATION_FAILED","不支持的订单筛选条件");
        if(page<1 || size<1 || size>50) throw error(400,"VALIDATION_FAILED","分页参数有误");
        var rows=trades.list(uid,null,size,(page-1L)*size,role,status);
        rows=rows.stream().map(this::decode).toList();
        return Map.of("items",rows,"total",trades.count(uid,role,status),"page",page,"size",size);
    }

    Order lock(long id,Long uid) {
        Long pid=trades.product(id);
        if(pid==null) throw unavailable();
        products.lock(pid);
        Order o=trades.lock(id);
        if(uid!=null && o.buyerId()!=uid && o.sellerId()!=uid) throw unavailable();
        return o;
    }

    void release(Order o,String state,String pause) {
        if(trades.release(o.productId(),state,pause)!=1)
            throw error(409,"ORDER_CHANGED","商品状态异常，交易未变更");
    }

    private void cancel(Order o,Long uid,String reason,String sellerAction) {
        boolean seller=uid!=null && o.sellerId()==uid;
        if(seller && !"RESUME".equals(sellerAction) && !"PAUSE".equals(sellerAction))
            throw error(400,"VALIDATION_FAILED","请选择恢复或暂停预约");
        String source=uid==null?"TIMEOUT":seller?"SELLER":"BUYER";
        if(trades.cancel(o.id(),source,reason)!=1) throw error(409,"ORDER_CHANGED","当前不能取消");
        if(seller)trades.removeSlot(o.slotId());
        release(o,"FREE",seller && "PAUSE".equals(sellerAction)?"SELLER":"NONE");
        event(uid,o,o.status(),"CANCELLED","预约已取消",seller?sellerAction+" "+reason:reason);
    }

    private void dispute(Order o,Long uid,String reason,List<String> files) {
        trades.freeze(o.id());
        trades.dispute(o.id(),uid,uid==null?"TIMEOUT":"MANUAL",reason);
        if(uid!=null && files!=null && !files.isEmpty()) {
            for(String key:files) {
                if(key==null)throw error(400,"BAD_IMAGE","凭证无效");
                ImageStore.checkOwner(uid,"DISPUTE",key);
                images.find(key);
            }
            trades.evidence(o.id(),uid,reason,encode(files));
        }
        event(uid,o,o.status(),"DISPUTED","订单已转入争议",reason);
    }

    private boolean expire(Order o) {
        if(o.dueAt()==null || trades.now().isBefore(o.dueAt()))return false;
        if("WAITING".equals(o.status()))cancel(o,null,"时段结束满两小时未确认",null);
        else dispute(o,null,"单方确认满回应期限",null);
        return true;
    }

    public void requireAdmin(long uid) {
        if(!"ADMIN".equals(users.profile(uid).get("role")))
            throw error(403,"FORBIDDEN","仅管理员可执行此操作");
    }

    public Object inspect(long uid,int page) {
        requireAdmin(uid);
        if(page<1) throw error(400,"VALIDATION_FAILED","页码无效");
        return products.inspect((page-1L)*20);
    }

    public Object inspection(long uid,long id){
        requireAdmin(uid);
        var item=products.inspection(id);
        if(item==null)throw unavailable();
        item.put("images",products.images(id));
        return item;
    }

    // The product lock also serializes this action with bookings, confirmations and expiry.
    public Object takedown(long admin,long pid,int version,String input) {
        requireAdmin(admin);
        String reason=required(input,2000,"下架原因");
        var product=products.lock(pid);
        if(product==null) throw unavailable();
        if(!Objects.equals(version,product.get("version")) || !"NORMAL".equals(product.get("audit_status")))
            throw error(409,"PRODUCT_CHANGED","商品状态已变化，请刷新后核对");
        Long id=trades.active(pid);
        products.block(pid);
        products.audit(pid,admin,version,reason);
        events.notice(trades.seller(pid),"AUDIT","PRODUCT",pid,"商品违规下架",reason,"BLOCK:"+pid+":"+version);
        String result="NONE";
        if(id!=null) {
            Order o=trades.lock(id);
            result=o.status();
            if("WAITING".equals(result)) {
                if(trades.cancel(id,"TAKEDOWN","商品违规下架")!=1) throw unavailable();
                release(o,"FREE","NONE");
                result="CANCELLED";
                event(null,o,o.status(),result,"违规下架，预约已取消","TAKEDOWN");
            } else if("ONE_CONFIRMED".equals(result)) {
                trades.freeze(id);
                trades.dispute(id,null,"TAKEDOWN","商品违规下架");
                result="DISPUTED";
                event(null,o,o.status(),result,"违规下架，订单转入争议","TAKEDOWN");
            }
        }
        return Map.of("auditStatus","BLOCKED","orderStatus",result);
    }

    public void expire(long id) {expire(lock(id,null));}

    public Object act(long uid,long id,String action,Action data) {
        Order o=lock(id,uid);
        // Commit the deadline transition even if the browser sent a stale action.
        if(expire(o))return detail(uid,id);
        boolean waiting="WAITING".equals(o.status());
        boolean one="ONE_CONFIRMED".equals(o.status());
        if("cancel".equals(action) && "CANCELLED".equals(o.status())) return detail(uid,id);
        if("confirm".equals(action) && "COMPLETED".equals(o.status()))return detail(uid,id);
        if("confirm".equals(action) && (waiting||one)) {
            if((uid==o.buyerId()?o.buyerConfirmedAt():o.sellerConfirmedAt())!=null)return detail(uid,id);
            trades.confirm(id,uid,one);
            if(one) {
                release(o,"SOLD","NONE");
                trades.settle(id);
            }
            event(uid,o,o.status(),one?"COMPLETED":"ONE_CONFIRMED",one?"已成交并模拟结算":"一方已确认交接",null);
        } else if(waiting && "cancel".equals(action) && data!=null) {
            cancel(o,uid,required(data.reason(),2000,"取消原因"),data.sellerAction());
        } else if(one && "disputes".equals(action) && data!=null) {
            dispute(o,uid,required(data.reason(),2000,"争议原因"),data.imageKeys());
        } else throw error(409,"ORDER_CHANGED","订单已变化，请刷新");
        return detail(uid,id);
    }

    public Object messages(long uid,long id,long after) {
        detail(uid,id);
        return messagePage(id,after,uid);
    }

    Object messagePage(long id,long after,long viewer){
        var rows=trades.messages(id,after,viewer);
        rows.forEach(row->row.put("mine",flag(row.get("mine"))));
        boolean more=rows.size()>100;
        if(more)rows.remove(100);
        return Map.of("items",rows,"hasMore",more,"nextAfterId",rows.isEmpty()?String.valueOf(after):rows.get(rows.size()-1).get("id"));
    }

    public Object send(long uid,long id,String body) {
        Order o=lock(id,uid);
        if(expire(o))return Map.of("expired",true);
        if(!Set.of("WAITING","ONE_CONFIRMED").contains(o.status()))
            throw error(409,"ORDER_CHANGED","当前订单已停止留言");
        trades.send(id,uid,required(body,2000,"留言"));
        long message=products.insertedId();
        trades.notifyUser(o.buyerId()==uid?o.sellerId():o.buyerId(),id,"MESSAGE:"+message,"订单有新留言");
        return Map.of("id",String.valueOf(message));
    }
}
