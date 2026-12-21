<template>
<section class="case my-cases">
  <h2>我的审核</h2>
  <nav class="mail-tabs review-tabs" aria-label="审核分类">
    <button v-for="(label,key) in tabs" :key="key" :aria-pressed="String(tab===key)"
      :disabled="busy" @click="load(key,1)">{{label}}</button>
  </nav>
  <div class="panel-actions">
    <button v-if="onlyId" class="link" :disabled="busy" @click="load(tab,1)">‹ 全部{{tabs[tab]}}</button>
    <label v-else-if="reports" class="review-filter">
      <select aria-label="举报状态" :value="status" :disabled="busy" @change="load(tab,1,null,$event.target.value)">
        <option value="">全部状态</option><option value="PENDING">待处理</option><option value="RESOLVED">已处理</option>
      </select>
    </label>
    <span v-else class="meta">每条处罚可申诉一次</span>
    <button class="link" :disabled="busy" @click="reload"><i class="el-icon-refresh"></i> 刷新</button>
  </div>
  <p v-if="success" role="status">{{success}}</p>
  <p v-if="busy&&!active" role="status">正在加载审核记录…</p>
  <p v-if="error&&!active" role="alert">{{error}} <button class="link" @click="reload">重新加载</button></p>
  <div class="mail-empty" v-if="!busy&&!error&&!rows.length">
    <i class="el-icon-document-checked"></i>
    <p>{{page>1?'已到最后一页':reports?'暂无'+(labels[status]||'')+'举报记录':'暂无处罚记录'}}</p>
    <button v-if="status" class="link" @click="load(tab,1)">查看全部举报</button>
  </div>
  <article class="review-entry" v-for="r in rows" :key="tab+r.id">
    <div class="review-title">
      <h3>{{reports?labels[r.type]:labels[r.currentType]}}</h3>
      <span :class="['review-badge',reports?r.status:r.penaltyState]">{{reports?labels[r.result||r.status]:states[r.penaltyState]}}</span>
    </div>
    <small v-if="reports">举报 #{{r.id}} · {{time(r.createdAt)}}<span v-if="r.orderId"> · 订单 #{{r.orderId}}</span></small>
      <small v-else>处罚 #{{r.id}} · {{time(r.startsAt)}} 生效</small>
    <template v-if="reports">
      <p class="desc">{{r.description}}</p>
      <div class="review-note" v-if="r.reason"><b>处理意见 · {{time(r.handledAt)}}</b><p class="desc">{{r.reason}}</p></div>
      <p v-else class="meta">处理完成后会收到站内通知。</p>
    </template>
    <template v-else>
      <p class="desc">{{r.reason}}</p>
      <p class="meta" v-if="r.revokedAt">{{time(r.revokedAt)}} 已撤销本条处罚</p>
      <p class="meta" v-else-if="r.endsAt">限制截止 · {{time(r.endsAt)}}</p>
      <p class="meta" v-if="r.decision==='REDUCE'">原处罚 · {{labels[r.originalType]}} {{r.originalDays?r.originalDays+' 天':''}}</p>
      <div v-if="r.appealId" class="review-note">
        <b>申诉 #{{r.appealId}} · {{labels[r.decision||r.status]}}</b>
        <small v-if="r.appealedAt">{{time(r.appealedAt)}}</small>
        <p class="desc">{{r.appealReason}}</p>
        <template v-if="r.opinion"><b>处理意见 · {{time(r.decidedAt)}}</b><p class="desc">{{r.opinion}}</p></template>
      </div>
      <form v-else-if="active===r.id" class="appeal" @submit.prevent="appeal(r)">
        <label><span class="counter">{{reason.length}} / 2000</span>申诉理由
          <textarea required v-model.trim="reason" :disabled="busy" maxlength="2000" placeholder="说明需要复查的情况，可附图片"></textarea>
        </label>
        <proof-picker ref="proof" :busy="busy"/>
        <p class="meta">本条处罚只能申诉一次。提交后无法修改，原处罚期限不变。</p>
        <p v-if="error" role="alert">{{error}}</p>
        <button class="primary" :disabled="busy">{{busy?'正在提交…':'提交申诉'}}</button>
        <button type="button" class="link" :disabled="busy" @click="edit(null)">取消</button>
      </form>
      <button v-else class="link" :disabled="busy" @click="edit(r.id)">发起申诉</button>
    </template>
  </article>
  <nav class="tabs" v-if="!onlyId&&(page>1||rows.length===20)" aria-label="审核记录翻页">
    <button v-if="page>1" :disabled="busy" @click="load(tab,page-1,null,status)">上一页</button>
    第 {{page}} 页
    <button v-if="rows.length===20" :disabled="busy" @click="load(tab,page+1,null,status)">下一页</button>
  </nav>
</section>
</template>
<script>
import {actions} from './community'
import {api} from '../api/client'
import ProofPicker from './ProofPicker.vue'
export default {
  components:{ProofPicker},mixins:[actions],props:['target'],
  data:()=>({
    rows:[],page:1,active:null,reason:'',tab:'reports',status:'',onlyId:null,
    tabs:{reports:'举报记录',penalties:'处罚与申诉'},
    states:{ACTIVE:'限制中',EXPIRED:'已到期',WARNING:'不限制交易',REVOKED:'已撤销'}
  }),
  computed:{reports(){return this.tab==='reports'}},
  created(){this.load(this.target?.targetType==='PENALTY'?'penalties':'reports',1,this.target?.targetId)},
  methods:{
    canLeave(){
      if(!this.active)return true
      const dirty=this.reason||this.$refs.proof?.[0]?.pictures.length
      return !this.busy&&(!dirty||window.confirm('申诉尚未提交，确定放弃填写的内容吗？'))
    },
    edit(id){
      if(!this.canLeave())return
      this.active=id;this.reason='';this.error='';this.success=''
      if(id)this.$nextTick(()=>this.$el.querySelector('.appeal textarea')?.focus())
    },
    reload(){this.load(this.tab,this.page,this.onlyId,this.status)},
    load(tab,page,id=null,status=''){
      if(!this.canLeave())return
      this.run(async()=>{
        this.tab=tab;this.page=page;this.onlyId=id;this.status=status
        this.rows=[];this.active=null;this.reason=''
        this.$el?.closest('dialog')?.scrollTo(0,0)
        const query=id?'/'+id:'?page='+page+(status?'&status='+status:'')
        const data=await api('/me/'+tab+query)
        this.rows=id?[data]:data
        if(!this.reports)this.$emit('sync')
      })
    },
    appeal(row){this.run(async()=>{
      if(!this.reason)throw Error('请填写申诉理由')
      if(!window.confirm('每条处罚仅可申诉一次，确认提交？'))return
      const imageKeys=await this.$refs.proof[0].uploadAll('APPEAL')
      const i=this.rows.indexOf(row)
      // Never repeat a write when only its response was lost.
      let receipt
      try{
        receipt=await api('/penalties/'+row.id+'/appeals','POST',{reason:this.reason,imageKeys})
      }catch(e){
        if(e.code==='FORBIDDEN'){this.rows=[];this.active=null;throw e}
        if(e.code&&e.code!=='STATE_CHANGED')throw e
      }
      if(receipt){
        this.$set(this.rows,i,{...row,...receipt,appealReason:this.reason})
        this.active=null;this.reason=''
        this.success='申诉 #'+receipt.appealId+' 已提交，处理后会收到站内通知。'
        this.$el.closest('dialog')?.scrollTo(0,0)
      }
      let fresh
      try{fresh=await api('/me/penalties/'+row.id)}
      catch(e){
        if(e.code==='FORBIDDEN'){this.rows=[];this.active=null;throw e}
        throw Error(receipt?'暂时无法更新记录，请刷新查看，无需再次提交。':'未能确认提交结果，请先刷新核对申诉记录。')
      }
      if(!fresh.appealId)throw Error('尚未查到申诉记录，请稍后重试。')
      this.$set(this.rows,i,fresh)
      if(!receipt){
        this.active=null;this.reason=''
        this.success='已查到申诉 #'+fresh.appealId+'，无需重复提交。'
        this.$el.closest('dialog')?.scrollTo(0,0)
      }
    })}
  }
}
</script>
