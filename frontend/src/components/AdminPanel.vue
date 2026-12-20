<template>
<section class="case">
  <h2>管理工作台</h2>
  <nav class="tabs"><button v-for="(name,key) in tabs" :key="key" :aria-pressed="tab===key" :disabled="busy" @click="go(key)">{{name}}</button></nav>
  <template v-if="tab==='stats'">
    <form @submit.prevent="go('stats')">
      <div class="pair">
        <label>起始日（含）<input type="date" v-model="from"></label>
        <label>截止日（不含）<input type="date" v-model="to"></label>
      </div>
      <button class="link">按日期统计</button>
    </form>
    <div class="metrics">
      <button v-for="(name,k) in metrics" :key="k" @click="drill(k)">
        {{name}}<b>{{k==='simulatedAmount'?'¥':''}}{{stats[k]??'—'}}</b>
      </button>
    </div>
    <p class="meta">按完成或取消时间统计。待处理举报显示当前存量，点击指标核对明细。</p>
  </template>
  <template v-else-if="!item">
    <select v-if="options" v-model="filter" :disabled="busy" @change="load(1)" aria-label="处理状态">
      <option value="">全部记录</option>
      <option v-for="k in options" :key="k" :value="k">{{filters[k]||labels[k]}}</option>
    </select>
    <button class="link" @click="load(page)">刷新列表</button>
    <button class="order-row" v-for="r in rows" :key="r.id" @click="select(r.id)">
      <small>#{{r.id}} · {{time(r.createdAt)}} · {{labels[r.result||r.status||r.triggerType]}} {{r.handlerId&&!r.result?'已领取':''}}</small>
      <b>{{r.title||labels[r.type]||r.reason||keys(r.snapshot).title}}</b> {{r.description}}
      <span v-if="r.agreedPrice"> · ¥{{r.agreedPrice}} · {{time(r.completedAt||r.cancelledAt)}}</span>
    </button>
    <p v-if="!busy&&!rows.length">暂无记录</p>
    <button class="link" v-if="page>1" @click="load(page-1)">上一页</button>
    <button class="link" v-if="rows.length===20" @click="load(page+1)">下一页</button>
  </template>
  <template v-else>
    <button class="link" @click="load(page)">‹ 返回列表</button>
    <h3>#{{item.id}}　{{item.title||labels[item.type]||tabs[tab]}}</h3>
    <p>{{item.description}} {{item.reason}} {{item.decisionReason}} {{item.opinion}}</p>
    <template v-if="tab==='orders'">
      <p>{{keys(item.snapshot).title}} · ¥{{item.agreedPrice}} · {{labels[item.status]}}</p>
      <p>{{keys(item.snapshot).description}} · {{keys(item.snapshot).place}}</p>
      <p v-for="(l,i) in item.logs" :key="i">{{time(l.createdAt)}} · {{l.actorType}} · {{labels[l.toState]||l.action}}</p>
    </template>
    <template v-if="tab==='disputes'">
      <p>订单 #{{item.orderId}} · ¥{{item.agreedPrice}} · {{labels[item.triggerType]}}</p>
      <p>买家确认 · {{time(item.buyerConfirmedAt)||'尚未确认'}}<br>卖家确认 · {{time(item.sellerConfirmedAt)||'尚未确认'}}</p>
      <button v-if="!item.handlerId" class="primary" @click="claim" :disabled="busy">领取争议</button>
      <template v-if="assigned">
        <button class="link" @click="select(item.id)">更新凭证与留言</button>
        <h3>双方举证</h3>
        <article class="slot" v-for="e in evidence" :key="e.id">
          <small>{{e.authorId===item.buyerId?'买家':'卖家'}} · {{time(e.createdAt)}}</small>{{e.body}}
          <a v-for="k in keys(e.imageKeys)" :key="k" :href="'/api/files/'+k" target="_blank" rel="noopener"><img class="proof" :src="'/api/files/'+k" alt="凭证"></a>
        </article>
        <h3>订单留言</h3>
        <p v-for="m in messages" :key="m.id">{{time(m.createdAt)}} · {{m.nickname}}　{{m.body}}</p>
      </template>
    </template>
    <template v-if="tab==='reports'">
      <p>被举报人 · {{item.nickname}}　{{labels[item.type]}}</p>
      <div class="snapshots"><photo v-for="k in item.images" :key="k" :item="{coverKey:k}"/></div>
      <p v-if="item.penalized">本次举报已执行处罚。</p>
      <p v-if="item.reviewId">评价 · {{item.stars}} 星　{{item.reviewBody}}</p>
      <p v-if="item.productId">{{item.productDescription}} · 版本 {{item.version}}</p>
      <article class="slot" v-for="(e,i) in item.proof" :key="i">
        <img v-if="e.fileKey" class="proof" :src="'/api/files/'+e.fileKey" alt="举报凭证">
        <span v-else>{{e.nickname}} · {{time(e.createdAt)}}　{{e.body}}</span>
      </article>
    </template>
    <template v-if="tab==='product-audits'">
      <p>提交版本 {{item.productVersion}} · 当前版本 {{item.version}} · ¥{{item.price}}</p>
      <p>{{item.faultText}}</p>
      <div class="snapshots"><photo v-for="k in item.images" :key="k" :item="{coverKey:k}"/></div>
      <p v-for="a in item.history" :key="a.id">{{time(a.createdAt)}} · {{labels[a.result]}} {{a.reason}}</p>
    </template>
    <template v-if="tab==='appeals'">
      <p>原处罚 · {{labels[item.originalType]}} {{item.originalDays?item.originalDays+' 天':''}}　{{item.penaltyReason}}</p>
      <img v-for="k in keys(item.imageKeys)" :key="k" class="proof" :src="'/api/files/'+k" alt="申诉凭证">
    </template>
    <form v-if="choices.length||punish" @submit.prevent="decide">
      <label v-if="!punish">处理结果<select required v-model="result">
        <option disabled value="">请选择</option><option v-for="k in choices" :key="k" :value="k">{{labels[k]}}</option>
      </select></label>
      <label v-if="punish||result==='REDUCE'">处罚档位<select v-model="level">
        <option value="WARNING">警告</option><option v-for="n in [3,7,30]" :key="n" :value="n">限制 {{n}} 天</option>
        <option v-if="punish" value="PERMANENT">永久限制交易</option>
      </select></label>
      <label>{{punish?'处罚理由':'处理意见'}}<textarea v-model.trim="reason" required maxlength="2000"></textarea></label>
      <button class="primary" :disabled="busy">{{punish?'确认处罚':'确认处理'}}</button>
    </form>
  </template>
  <p v-if="success" role="status">{{success}}</p><p v-if="error" role="alert">{{error}}</p>
</section>
</template>
<script>
import {actions} from './community'
import {api} from '../api/client'
import Photo from './Photo.vue'
export default {
  components:{Photo},mixins:[actions],props:['me'],
  data:()=>({
    tab:'stats',tabs:{stats:'统计',orders:'订单',disputes:'争议',reports:'举报','product-audits':'复核',appeals:'申诉'},
    metrics:{completedCount:'成交件数',simulatedAmount:'模拟成交额',cancelledCount:'取消订单',pendingReportCount:'待处理举报'},
    filters:{OPEN:'待领取',MINE:'我经办的',CLOSED:'已裁定'},filter:'',stats:{},rows:[],item:null,
    evidence:[],messages:[],page:1,from:'',to:'',range:'',detailQuery:'',result:'',level:'WARNING',reason:''
  }),
  computed:{
    options(){
      if(this.tab==='disputes')return ['OPEN','MINE','CLOSED']
      if(this.tab==='product-audits')return ['PENDING','APPROVE','REJECT','BLOCKED']
      if(this.tab!=='orders')return ['PENDING','RESOLVED']
    },
    assigned(){return this.item?.handlerId!=null&&String(this.item.handlerId)===this.me.id&&!this.item.result},
    punish(){return this.tab==='reports'&&this.item.status==='RESOLVED'&&this.item.result!=='KEEP'&&!this.item.penalized},
    choices(){
      if(this.tab==='disputes')return this.assigned?['COMPLETE','CANCEL']:[]
      if(this.tab==='product-audits')return this.item.result==='PENDING'?['APPROVE','REJECT']:[]
      if(this.item.status!=='PENDING')return []
      if(this.tab==='appeals')return ['UPHOLD','REDUCE','REVOKE']
      if(this.tab==='reports')return ['KEEP',...(this.item.productId?['TAKEDOWN']:this.item.reviewId?['HIDE','INVALIDATE']:['VIOLATION'])]
      return []
    },
    path(){return '/admin/'+this.tab}
  },
  created(){this.go('stats')},
  beforeDestroy(){clearInterval(this.timer)},
  methods:{
    clear(){
      clearInterval(this.timer);this.item=null;this.messages=[];this.evidence=[];this.reason='';this.result='';this.level='WARNING'
    },
    go(tab,query=''){
      if(this.busy)return
      this.clear();this.tab=tab;this.rows=[];this.detailQuery=query;this.filter=this.options?.[0]||''
      if(tab==='stats')this.run(async()=>{
        if(this.from&&this.to&&this.from>=this.to)throw Error('截止日须晚于起始日')
        const q=(this.from?'&from='+this.from+'T00:00:00':'')+(this.to?'&to='+this.to+'T00:00:00':'')
        this.stats=await api('/admin/stats?'+q);this.range=q
      })
      else this.load(1)
    },
    drill(k){
      if(k==='pendingReportCount')return this.go('reports')
      this.go('orders',this.range+(k==='cancelledCount'?'&status=CANCELLED&timeField=cancelledAt':'&status=COMPLETED&timeField=completedAt'))
    },
    async list(page){
      this.clear()
      const param=this.tab==='product-audits'?'result':'status'
      this.rows=await api(this.path+'?page='+page+this.detailQuery+(this.filter?'&'+param+'='+this.filter:''))
      this.page=page
    },
    load(page){this.run(()=>this.list(page))},
    select(id){this.run(()=>this.detail(id))},
    async detail(id){
      this.clear()
      const url=this.path+'/'+id
      this.item=await api(url)
      if(!this.assigned)return
      try{
        this.evidence=await this.pages(url+'/evidence')
        let after=0,more=true
        while(more){
          const data=await api(url+'/messages?afterId='+after)
          this.messages.push(...data.items);after=data.nextAfterId;more=data.hasMore
        }
        if(!this._isDestroyed)this.timer=setInterval(async()=>{
          if(this.busy)return
          const current=this.item
          const fresh=await api(url).catch(()=>null)
          if(current===this.item&&(!fresh||fresh.result)){this.clear();this.load(1)}
        },6000)
      }catch(e){this.clear();throw e}
    },
    claim(){this.run(async()=>{
      const id=this.item.id
      await api(this.path+'/'+id+'/claim','POST')
      await this.detail(id)
    })},
    decide(){this.run(async()=>{
      const r=this.item,punish=this.punish
      const type=typeof this.level==='number'?'TEMP':this.level
      const body={type,days:type==='TEMP'?this.level:null,reason:this.reason,opinion:this.reason,result:this.result,
        decision:this.result,productVersion:r.productVersion||r.version,userId:r.userId,reportId:r.id}
      if(!window.confirm(punish?'确认执行处罚？':'确认提交此处理结果？'))return
      await api(punish?'/admin/penalties':this.path+'/'+r.id+'/decision','POST',body)
      this.$emit('updated')
      if(this.tab==='reports'&&!punish&&this.result!=='KEEP')await this.detail(r.id)
      else await this.list(this.page)
      this.success=punish?'已执行处罚':'已保存处理结果'
    })}
  }
}
</script>
