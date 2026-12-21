package com.hzx.market.service;

import com.hzx.market.mapper.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.hzx.market.common.Api.*;

@Service
public class ProductService {
    private final ProductMapper products;
    private final AccountMapper accounts;
    private final AccountService users;
    private final ImageStore images;
    private final ObjectMapper json;
    public static final List<List<Integer>> SCENES=List.of(List.of(),List.of(1,2),List.of(1,4),List.of(3,5,6),List.of(2,7));

    public ProductService(ProductMapper products, AccountMapper accounts, AccountService users, ImageStore images, ObjectMapper json) {
        this.json=json;
        this.products=products;
        this.accounts=accounts;
        this.users=users;
        this.images=images;
    }

    public record Query(String scope,Long uid,Long id,String keyword,Long categoryId,List<Integer> sceneIds,
                        BigDecimal minPrice, BigDecimal maxPrice,String conditionCode,Long sellerId,int size,long offset) {}
    public record Slot(LocalDateTime startAt, LocalDateTime endAt,String place) {}
    public record Draft(Long categoryId,String title,String description,BigDecimal price,String conditionCode,
                        String area,String edition,String model,String faultText,List<String> imageKeys,
                        List<Slot> slots,Integer version) {
        public Draft {
            // PATCH merges the previous values before binding the new category.
            if (!Long.valueOf(2).equals(categoryId)) edition=null;
            if (!Long.valueOf(1).equals(categoryId)) {
                model=null;
                faultText=null;
            }
        }
    }

    private static boolean flag(Object value) {
        return Boolean.TRUE.equals(value) || (value instanceof Number n && n.intValue()!=0);
    }

    @Transactional(readOnly=true)
    public Object read(Query q) {
        if(q.size()<1 || q.size()>50 || q.offset()<0 || q.minPrice()!=null && q.minPrice().signum()<0
                || q.maxPrice()!=null && q.maxPrice().compareTo(q.minPrice()==null?BigDecimal.ZERO:q.minPrice())<0)
            throw error(400,"VALIDATION_FAILED","请检查价格范围和页码");
        var rows=products.list(q);
        for(var row:rows) {
            boolean visible=flag(row.remove("visible"));
            if(!visible && !"mine".equals(q.scope())) {
                row.keySet().retainAll(Set.of("id","addedAt","viewedAt"));
                row.put("availability","HIDDEN");
                row.put("favorited","favorites".equals(q.scope()));
                continue;
            }
            boolean restricted=flag(row.remove("restricted"));
            row.put("availability",!visible?"HIDDEN":restricted?"UNAVAILABLE":flag(row.get("hasSlots"))?"AVAILABLE":"NO_SLOTS");
            row.put("favorited",flag(row.get("favorited")));
            row.remove("hasSlots");
            if(q.id()!=null) {
                var actions=new ArrayList<String>();
                boolean owner=String.valueOf(q.uid()).equals(row.get("sellerId"));
                if(owner && !"NORMAL".equals(row.get("auditStatus")))row.put("auditReason",products.latestOpinion(q.id()));
                if(owner && "FREE".equals(row.get("tradeStatus"))){
                    if(!"PENDING".equals(row.get("auditStatus")))actions.add("EDIT");
                    if("BLOCKED".equals(row.get("auditStatus"))&&products.revised(q.uid(),q.id()))actions.add("RESUBMIT");
                    if("NORMAL".equals(row.get("auditStatus"))){
                        if("NONE".equals(row.get("pauseReason")))actions.add("PAUSE");
                        else if(!restricted)actions.add("RELIST");
                    }
                }
                if(visible && q.uid()!=null){
                    var viewer=users.profile(q.uid());
                    if("USER".equals(viewer.get("role"))){
                        actions.add("FAVORITE");
                        if(!owner && "AVAILABLE".equals(row.get("availability")) &&
                            Boolean.TRUE.equals(viewer.get("verified")) && !Boolean.TRUE.equals(viewer.get("tradeRestricted")))
                            actions.add("BOOK");
                    }
                }
                row.put("allowedActions",actions);
                row.put("seller",users.publicProfile(Long.parseLong(row.get("sellerId").toString())));
                row.put("imageKeys",products.images(q.id()));
                row.put("slots",products.slots(q.id()));
            }
        }
        if(q.id()!=null) {
            if(rows.isEmpty()) throw error(404,"UNAVAILABLE","商品暂不可用");
            return rows.get(0);
        }
        return Map.of("items",rows,"total",products.count(q),"size",q.size(),"page",1+q.offset()/q.size());
    }

    @Transactional
    public Object behavior(Long uid,long id,String action) {
        if(uid!=null && !"USER".equals(users.profile(uid).get("role"))){
            if(!"view".equals(action))throw error(403,"FORBIDDEN","管理员不能操作个人收藏");
            // Inspection traffic is not student preference data.
            uid=null;
        }
        var p=products.lock(id);
        if("remove".equals(action)) {
            products.remove(uid,id);
            return Map.of("favorited",false);
        }
        if(p==null || !"FREE".equals(p.get("trade_status")) || !"NORMAL".equals(p.get("audit_status"))
                || !"NONE".equals(p.get("pause_reason"))) throw error(404,"UNAVAILABLE","商品暂不可用");
        long cat=((Number)p.get("category_id")).longValue();
        if("favorite".equals(action)) {
            products.add(uid,id,cat);
            return Map.of("favorited",true);
        }
        products.increment(id);
        if(uid!=null) products.viewed(uid,id,cat);
        return Map.of("viewCount",((Number)p.get("view_count")).longValue()+1);
    }

    private Map<String,Object> editable(long uid,long id,Integer version) {
        var row=products.lock(id);
        if(row==null || ((Number)row.get("seller_id")).longValue()!=uid)
            throw error(404,"UNAVAILABLE","商品不可用");
        if(!"FREE".equals(row.get("trade_status")) || "PENDING".equals(row.get("audit_status"))
                || !Objects.equals(version,row.get("version")))
            throw error(409,"PRODUCT_CHANGED","商品已锁定或已更新，请刷新后重试");
        return row;
    }

    @Transactional
    public Map<String,Object> pause(long uid,long id,Integer version,boolean pause) {
        accounts.lock(uid);
        var p=editable(uid,id,version);
        if(!"NORMAL".equals(p.get("audit_status")))throw error(409,"AUDIT_REQUIRED","商品需先通过复核");
        if(!pause && Boolean.TRUE.equals(users.profile(uid).get("tradeRestricted")))throw error(403,"TRADE_RESTRICTED","当前账号限制交易");
        products.pause(id,pause?"SELLER":"NONE");
        return Map.of("version",version+1);
    }

    private static final Set<String> EDIT_FIELDS=Set.of("categoryId","title","description","price",
            "conditionCode","area","edition","model","faultText","imageKeys","slots","version");

    @Transactional
    public Map<String,Object> patch(long uid,long id,ObjectNode input,boolean onlySlots) {
        if(!input.path("version").isIntegralNumber() || !input.path("version").canConvertToInt()
                || input.size()<2 || (onlySlots && (!input.has("slots") || input.size()!=2)))
            throw error(400,"VALIDATION_FAILED","需提交版本及有效的修改内容");
        accounts.lock(uid);
        editable(uid,id,input.get("version").intValue());
        var q=new Query("mine",uid,id,null,null,null,null,null,null,null,1,0);
        ObjectNode merged=json.valueToTree(read(q));
        merged.retain(EDIT_FIELDS);
        input.fields().forEachRemaining(field->{
            if(!EDIT_FIELDS.contains(field.getKey())) throw error(400,"VALIDATION_FAILED","不能修改该字段");
            merged.set(field.getKey(),field.getValue());
        });
        Draft draft;
        try { draft=json.convertValue(merged,Draft.class); }
        catch(IllegalArgumentException e){throw error(400,"VALIDATION_FAILED","商品字段格式错误");}
        return persist(uid,id,draft,input.has("slots"));
    }

    @Transactional
    public Map<String,Object> save(long uid,Long id,Draft p) {
        return persist(uid,id,p,true);
    }

    private static String clean(Object value){
        return value==null?"":value.toString().strip();
    }

    private boolean changed(long id,Map<String,Object> current,Draft p,List<String> previous,boolean replaceSlots){
        if(!Objects.equals(current.get("category_id"),p.categoryId())
                || p.price().compareTo((BigDecimal)current.get("price"))!=0
                || !previous.equals(p.imageKeys()))return true;
        if(!clean(current.get("title")).equals(clean(p.title()))
                || !clean(current.get("description")).equals(clean(p.description()))
                || !clean(current.get("condition_code")).equals(clean(p.conditionCode()))
                || !clean(current.get("area")).equals(clean(p.area()))
                || !clean(current.get("edition")).equals(clean(p.edition()))
                || !clean(current.get("model")).equals(clean(p.model()))
                || !clean(current.get("fault_text")).equals(clean(p.faultText())))return true;
        if(!replaceSlots)return false;
        var order=Comparator.comparing(Slot::startAt).thenComparing(Slot::endAt).thenComparing(Slot::place);
        var old=products.slots(id).stream().map(s->new Slot((LocalDateTime)s.get("startAt"),
                (LocalDateTime)s.get("endAt"),clean(s.get("place")))).sorted(order).toList();
        var next=p.slots().stream().map(s->new Slot(s.startAt(),s.endAt(),clean(s.place()))).sorted(order).toList();
        return !old.equals(next);
    }

    private Map<String,Object> persist(long uid,Long id,Draft p,boolean replaceSlots) {
        accounts.lock(uid);
        var profile=users.profile(uid);
        if(!"USER".equals(profile.get("role")) || !Boolean.TRUE.equals(profile.get("verified")))
            throw error(403,"VERIFY_REQUIRED","请先完成模拟校园认证");
        if(id==null && Boolean.TRUE.equals(profile.get("tradeRestricted")))
            throw error(403,"TRADE_RESTRICTED","当前账号限制交易");
        var current=id==null?null:editable(uid,id,p.version());
        required(p.title(),120,"标题");
        required(p.area(),100,"面交区域");
        required(p.description(),10000,"描述");
        required(p.conditionCode(),32,"成色");
        if(p.categoryId()==null || products.categories().stream().noneMatch(c->String.valueOf(p.categoryId()).equals(c.get("id")))
                || p.price()==null || p.price().signum()<0 || p.price().scale()>2 || p.price().compareTo(new BigDecimal("99999999.99"))>0
                || p.imageKeys()==null || p.imageKeys().isEmpty() || p.slots()==null
                || p.edition()!=null && p.edition().length()>80 || p.model()!=null && p.model().length()>80)
            throw error(400,"VALIDATION_FAILED","请检查分类、价格、图片与面交安排");
        List<String> previous=id==null?List.of():products.images(id);
        for(String key:p.imageKeys()) {
            if(key==null) throw error(400,"BAD_IMAGE","图片无效");
            if(!previous.contains(key)) {
                ImageStore.checkOwner(uid,"PRODUCT",key);
                images.find(key);
            }
        }
        if(replaceSlots) for(Slot s:p.slots()) {
            if(s==null || s.startAt()==null || s.endAt()==null || !s.startAt().isAfter(LocalDateTime.now(ZoneId.of("Asia/Shanghai")))
                    || !s.endAt().isAfter(s.startAt()))
                throw error(400,"INVALID_SLOT","时间须在未来，且结束晚于开始");
            required(s.place(),160,"面交地点");
        }
        boolean creating=id==null;
        if(creating) {
            products.insert(uid,p);
            id=products.insertedId();
        } else {
            if("BLOCKED".equals(current.get("audit_status"))){
                if(!changed(id,current,p,previous,replaceSlots))
                    throw error(409,"REVISION_REQUIRED","商品内容未变更，请按审核意见修改后再保存");
                if(products.recordRevision(uid,id)!=1)
                    throw error(409,"AUDIT_REQUIRED","缺少商品审核记录，请联系管理员");
            }
            products.update(id,p);
            products.clearImages(id);
            if(replaceSlots) products.clearSlots(id);
        }
        for(int i=0;i<p.imageKeys().size();i++) products.image(id,p.imageKeys().get(i),i);
        if(replaceSlots) for(Slot s:p.slots()) products.slot(id,s);
        return Map.of("id",String.valueOf(id),"version",creating?1:p.version()+1);
    }
}
