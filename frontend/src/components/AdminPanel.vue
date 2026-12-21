<template>
<section class="case admin-panel">
  <h2>管理工作台</h2>
  <nav class="mail-tabs admin-tabs" aria-label="管理功能"><button v-for="(name,key) in tabs" :key="key" :aria-pressed="tab===key" :disabled="busy" @click="go(key)">{{name}}</button></nav>
  <template v-if="tab==='stats'">
    <form class="date-range" @submit.prevent="go('stats')">
      <div class="pair">
        <label>起始日（含）<input type="date" :disabled="busy" v-model="from"></label>
        <label>截止日（不含）<input type="date" :disabled="busy" v-model="to"></label>
      </div>
      <button class="primary" :disabled="busy">按日期统计</button>
    </form>
    <p v-if="stats.completedCount!=null" class="meta">{{period}} · 按完成或取消时间统计</p>
    <div class="metrics">
      <button v-for="(name,k) in metrics" :key="k" @click="drill(k)" :disabled="busy||stats[k]==null">
        <i class="el-icon-arrow-right"></i>{{name}}<b>{{k==='simulatedAmount'?'¥':''}}{{stats[k]??'—'}}</b>
      </button>
    </div>
    <p class="meta">点击指标查看明细。待处理举报显示当前数量，不受日期筛选影响。</p>
  </template>
  <template v-else-if="!item">
    <div class="panel-actions">
      <span v-if="detailQuery" class="meta">{{detailQuery.includes('CANCELLED')?'取消':'成交'}}订单 · {{period}}</span>
      <select v-if="options" v-model="filter" :disabled="busy" @change="load(1)" aria-label="处理状态">
        <option value="">全部记录</option>
        <option v-for="k in options" :key="k" :value="k">{{filters[k]||labels[k]}}</option>
      </select>
      <button class="link" :disabled="busy" @click="load(page)"><i class="el-icon-refresh"></i> 刷新列表</button>
    </div>
    <button class="order-row" v-for="r in rows" :key="r.id" :disabled="busy" @click="select(r.id)">
      <span v-if="tab==='disputes'" class="case-state">{{r.result?labels[r.result]:r.handlerId?'已领取':'待领取'}}</span>
      <small>#{{r.id}} · {{time(r.createdAt)}} · {{labels[r.result||r.status||r.triggerType]}}</small>
      <b>{{r.title||labels[r.type]||r.reason||keys(r.snapshot).title}}</b> {{r.description}}
      <span v-if="r.agreedPrice"> · ¥{{r.agreedPrice}} · {{time(r.completedAt||r.cancelledAt)}}</span>
    </button>
    <p v-if="!busy&&!error&&!rows.length" class="mail-empty">暂无{{filters[filter]||labels[filter]||''}}记录</p>
    <button class="link" v-if="page>1" @click="load(page-1)">上一页</button>
    <button class="link" v-if="rows.length===20" @click="load(page+1)">下一页</button>
  </template>
  <template v-else>
    <button class="link" :disabled="busy" @click="canLeave()&&load(page)">‹ 返回列表</button>
    <h3>#{{item.id}}　{{item.title||labels[item.type]||tabs[tab]}}</h3>
    <p v-if="tab!=='disputes'">{{item.description}} {{item.reason}} {{item.decisionReason}} {{item.opinion}}</p>
    <template v-if="tab==='orders'">
      <p>{{keys(item.snapshot).title}} · ¥{{item.agreedPrice}} · {{labels[item.status]}}</p>
      <p>{{keys(item.snapshot).description}} · {{keys(item.snapshot).place}}</p>
      <p v-for="(l,i) in item.logs" :key="i">{{time(l.createdAt)}} · {{l.actorType}} · {{labels[l.toState]||l.action}}</p>
    </template>
    <template v-if="tab==='disputes'">
      <p class="meta">订单 #{{item.orderId}} · ¥{{item.agreedPrice}} · {{labels[item.triggerType]}}</p>
      <div class="handover">
        <div v-for="side in ['buyer','seller']" :key="side">
          <b>{{side==='buyer'?'买家':'卖家'}}</b>
          <span>{{time(item[side+'ConfirmedAt'])||'尚未确认'}}</span>
        </div>
      </div>
      <div v-if="item.result">
        <h3>{{labels[item.result]}} · {{time(item.decidedAt)}}</h3>
        <p class="desc">{{item.decisionReason}}</p>
      </div>
      <template v-else-if="!item.handlerId">
        <p class="meta">领取后可查看申请原因、双方凭证与订单留言。</p>
        <button class="primary" @click="claim" :disabled="busy">领取争议</button>
      </template>
      <template v-else-if="assigned">
        <p v-if="item.reason" class="desc">申请原因 · {{item.reason}}</p>
        <div class="panel-actions">
          <h3>双方举证{{ready?' · '+evidence.length+' 条':''}}</h3>
          <button class="link" :disabled="busy" @click="run(refreshCase)">更新凭证与留言</button>
        </div>
        <template v-if="ready">
          <evidence-list :entries="evidence" :buyer-id="item.buyerId"/>
          <p v-if="!evidence.length" class="meta">双方暂无凭证。</p>
          <details class="case-messages">
            <summary>订单留言 · {{messages.length}} 条</summary>
            <p v-for="m in messages" :key="m.id" class="desc"><small>{{m.nickname}} · {{time(m.createdAt)}}</small>{{m.body}}</p>
          </details>
        </template>
        <p v-else-if="!busy" role="alert">{{error}}。材料尚未核对完整，请更新凭证与留言后再裁定。</p>
      </template>
      <p v-else class="meta">其他管理员正在经办，无法读取举证和留言。</p>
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
    <form v-if="choices.length||punish" class="decision" @submit.prevent="decide">
      <label v-if="!punish">处理结果<select required :disabled="busy" v-model="result">
        <option disabled value="">请选择</option><option v-for="k in choices" :key="k" :value="k">{{labels[k]}}</option>
      </select></label>
      <p v-if="assigned&&result" class="meta">{{consequence}}</p>
      <label v-if="punish||result==='REDUCE'">处罚档位<select v-model="level" :disabled="busy">
        <option value="WARNING">警告</option><option v-for="n in levels" :key="n" :value="n">限制 {{n}} 天</option>
        <option v-if="punish" value="PERMANENT">永久限制交易</option>
      </select></label>
      <p v-if="result==='REDUCE'" class="meta">减轻后仍从原处罚生效时间起算。警告不限制交易。</p>
      <label>{{punish?'处罚理由':'处理意见'}}<textarea :disabled="busy" v-model.trim="reason" required maxlength="2000"></textarea></label>
      <button class="primary" :disabled="busy||(assigned&&!ready)">{{punish?'确认处罚':'确认处理'}}</button>
    </form>
  </template>
  <p v-if="busy" role="status">正在处理…</p>
  <p v-if="success" role="status">{{success}}</p>
  <p v-if="error&&(!assigned||ready)" role="alert">{{error}}</p>
</section>
</template>
<script>
import {actions} from './community'
import {api} from '../api/client'
import EvidenceList from './EvidenceList.vue'
import Photo from './Photo.vue'
export default {
  components:{Photo,EvidenceList},mixins:[actions],props:['me'],
  data:()=>({
    tab:'stats',tabs:{stats:'统计',orders:'订单',disputes:'争议',reports:'举报','product-audits':'复核',appeals:'申诉'},
    metrics:{completedCount:'成交件数',simulatedAmount:'模拟成交额',cancelledCount:'取消订单',pendingReportCount:'待处理举报'},
    filters:{OPEN:'待领取',MINE:'我经办的',CLOSED:'已裁定'},filter:'',stats:{},rows:[],item:null,
    ready:false,period:'',evidence:[],messages:[],page:1,from:'',to:'',range:'',detailQuery:'',result:'',level:'WARNING',reason:''
  }),
  computed:{
    consequence(){return this.result==='COMPLETE'?'订单将成交并模拟结算，商品标为已售。':'订单将取消，商品暂停预约。'},
    options(){
      if(this.tab==='disputes')return ['OPEN','MINE','CLOSED']
      if(this.tab==='product-audits')return ['PENDING','APPROVE','REJECT','BLOCKED']
      if(this.tab!=='orders')return ['PENDING','RESOLVED']
    },
    assigned(){return this.item?.handlerId!=null&&String(this.item.handlerId)===this.me.id&&!this.item.result},
    punish(){return this.tab==='reports'&&this.item.status==='RESOLVED'&&this.item.result!=='KEEP'&&!this.item.penalized},
    levels(){return [3,7,30].filter(n=>this.punish||this.item.originalType==='PERMANENT'||n<this.item.originalDays)},
    choices(){
      if(this.tab==='disputes')return this.assigned?['COMPLETE','CANCEL']:[]
      if(this.tab==='product-audits')return this.item.result==='PENDING'?['APPROVE','REJECT']:[]
      if(this.item.status!=='PENDING')return []
      if(this.tab==='appeals')return this.item.originalType==='WARNING'?['UPHOLD','REVOKE']:['UPHOLD','REDUCE','REVOKE']
      if(this.tab==='reports')return ['KEEP',...(this.item.productId?['TAKEDOWN']:this.item.reviewId?['HIDE','INVALIDATE']:['VIOLATION'])]
      return []
    },
    path(){return '/admin/'+this.tab}
  },
  created(){this.go('stats')},
  beforeDestroy(){clearInterval(this.timer)},
  methods:{
    canLeave(){return !this.reason||window.confirm('处理意见尚未提交，确定放弃吗？')},
    clear(){
      clearInterval(this.timer)
      this.hideMaterials()
      this.item=null;this.rows=[];this.reason='';this.result='';this.level='WARNING'
    },
    go(tab,query=''){
      if(this.busy||!this.canLeave())return
      this.clear();this.tab=tab;this.detailQuery=query;this.filter=this.options?.[0]||''
      if(tab==='stats')this.run(async()=>{
        this.stats={}
        if(this.from&&this.to&&this.from>=this.to)throw Error('截止日须晚于起始日')
        const q=(this.from?'&from='+this.from+'T00:00:00':'')+(this.to?'&to='+this.to+'T00:00:00':'')
        this.stats=await api('/admin/stats?'+q);this.range=q
        this.period=this.from&&this.to?this.from+' 至 '+this.to+'（不含）':
          this.from?this.from+' 起':this.to?this.to+' 之前':'全部日期'
      })
      else this.load(1)
    },
    drill(k){
      if(k==='pendingReportCount')return this.go('reports')
      this.go('orders',this.range+(k==='cancelledCount'?'&status=CANCELLED&timeField=cancelledAt':'&status=COMPLETED&timeField=completedAt'))
    },
    async list(page){
      this.clear()
      this.page=page
      const param=this.tab==='product-audits'?'result':'status'
      this.rows=await api(this.path+'?page='+page+this.detailQuery+(this.filter?'&'+param+'='+this.filter:''))
    },
    load(page){this.run(()=>this.list(page))},
    select(id){this.run(()=>this.detail(id))},
    async detail(id){
      this.clear()
      this.item=await api(this.path+'/'+id)
      this.$el?.closest('dialog')?.scrollTo(0,0)
      if(this.assigned&&!this._isDestroyed){
        this.timer=setInterval(this.checkCase,6000)
        await this.readMaterials()
      }
    },
    hideMaterials(){
      this.ready=false;this.evidence=[];this.messages=[]
    },
    async readMaterials(){
      this.hideMaterials()
      const url=this.path+'/'+this.item.id
      try{
        const evidence=await this.pages(url+'/evidence')
        const messages=[]
        let after=0,more=true
        while(more){
          const data=await api(url+'/messages?afterId='+after)
          messages.push(...data.items);after=data.nextAfterId;more=data.hasMore
        }
        this.evidence=evidence;this.messages=messages;this.ready=true
      }catch(e){
        if(e.code==='FORBIDDEN')this.clear()
        throw e
      }
    },
    async refreshCase(){
      this.hideMaterials()
      try{this.item=await api(this.path+'/'+this.item.id)}
      catch(e){if(e.code==='FORBIDDEN')this.clear();throw e}
      if(this.assigned)await this.readMaterials()
      else{clearInterval(this.timer);this.reason='';this.result=''}
    },
    async checkCase(){
      if(this.busy||this.checking||!this.assigned)return
      const current=this.item
      this.checking=true
      try{
        const fresh=await api(this.path+'/'+current.id)
        if(current!==this.item||this.busy)return
        if(fresh.result||String(fresh.handlerId)!==this.me.id){
          this.clear();this.item=fresh;this.error=''
        }
      }catch(e){
        if(current!==this.item||this.busy)return
        if(e.code==='FORBIDDEN')this.clear()
        else this.hideMaterials()
        this.error=e.message
      }finally{this.checking=false}
    },
    claim(){this.run(async()=>{
      const id=this.item.id
      await api(this.path+'/'+id+'/claim','POST')
      await this.detail(id)
    })},
    decide(){this.run(async()=>{
      if(this.assigned&&!this.ready)return
      const r=this.item,punish=this.punish
      const type=typeof this.level==='number'?'TEMP':this.level
      const body={type,days:type==='TEMP'?this.level:null,reason:this.reason,opinion:this.reason,result:this.result,
        decision:this.result,productVersion:r.productVersion||r.version,userId:r.userId,reportId:r.id}
      const levelName=type==='TEMP'?'限制交易 '+this.level+' 天':this.labels[type]
      const prompt=this.assigned?'确认'+this.labels[this.result]+'？'+this.consequence:
        punish?'确认对「'+r.nickname+'」执行'+levelName+'？':
        this.result==='REDUCE'?'确认将处罚减为'+levelName+'？':'确认提交「'+this.labels[this.result]+'」？'
      if(!window.confirm(prompt))return
      try{
        await api(punish?'/admin/penalties':this.path+'/'+r.id+'/decision','POST',body)
      }catch(e){
        if(e.code==='FORBIDDEN')this.clear()
        else if(this.assigned&&e.code==='STATE_CHANGED')await this.refreshCase()
        throw e
      }
      this.$emit('updated')
      this.success=punish?'已执行处罚':'已保存处理结果'
      if(this.tab==='reports'&&!punish&&this.result!=='KEEP')await this.detail(r.id)
      else await this.list(this.page)
    })}
  }
}
</script>
