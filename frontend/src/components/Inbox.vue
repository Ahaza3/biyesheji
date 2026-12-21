<template>
<section class="inbox">
  <h2>消息中心 <span v-if="ready">{{total}} 条未读</span></h2>
  <nav aria-label="消息分类" class="mail-tabs">
    <button v-for="c in categories" :key="c||'all'" :aria-pressed="String(category===c)"
      :disabled="writing" @click="filter(c,unread)">
      {{labels[c]||'全部'}}<b v-if="c && counts[c]">{{counts[c]>99?'99+':counts[c]}}</b>
    </button>
  </nav>
  <div class="mail-tools">
    <label><input type="checkbox" :checked="unread" :disabled="writing" @change="filter(category,$event.target.checked)">仅未读</label>
    <button class="link" :disabled="busy" @click="load(page)"><i class="el-icon-refresh"></i> 刷新</button>
    <button class="link" :disabled="busy||!total" @click="all">全部已读</button>
  </div>
  <div role="alert" v-if="error">{{error}} <button class="link" :disabled="busy" @click="load(page)">重试</button></div>
  <div role="status" v-if="busy&&!quiet">{{writing?'正在更新…':'正在加载消息…'}}</div>
  <div role="status" v-else-if="success">{{success}}</div>
  <button class="mail-row" v-for="n in items" :key="n.id" :disabled="writing" :class="{fresh:!n.readAt}" @click="read(n)">
    <i :class="['mail-icon',icons[n.category]]" aria-hidden="true"></i>
    <span class="mail-copy">
      <span class="mail-meta">{{labels[n.category]}}<span v-if="!n.readAt"> · 未读</span><time>{{time(n.createdAt)}}</time></span>
      <strong>{{n.title}}</strong>
      <span v-if="n.orderTitle" class="mail-subject">#{{n.targetId}} · {{n.orderTitle}}</span>
      <span v-if="!n.orderTitle||n.body!=='请进入订单详情查看'">{{n.body}}</span>
    </span>
    <i class="el-icon-arrow-right" aria-hidden="true"></i>
  </button>
  <div class="mail-empty" v-if="ready&&!items.length&&!error">
    <i class="el-icon-message"></i>
    <p>{{unread?'没有未读消息':category?'这个分类暂无消息':'暂无消息'}}</p>
    <button v-if="category||unread" class="link" @click="filter('',false)">查看全部消息</button>
  </div>
  <nav v-if="page>1||hasMore" class="tabs" aria-label="消息翻页">
    <button v-if="page>1" :disabled="busy" @click="load(page-1)">上一页</button>
    第 {{page}} 页
    <button v-if="hasMore" :disabled="busy" @click="load(page+1)">下一页</button>
  </nav>
</section>
</template>
<script>
import {labels} from './community'
import {api} from '../api/client'
export default {
  props:['initial'],
  data(){return {
    labels,categories:['','TRADE','INTERACTION','AUDIT','SYSTEM'],
    icons:{TRADE:'el-icon-tickets',INTERACTION:'el-icon-chat-dot-round',AUDIT:'el-icon-document-checked',SYSTEM:'el-icon-bell'},
    items:[],page:this.initial?.page||1,category:this.initial?.category||'',unread:this.initial?.unread||false,
    total:0,counts:{},throughId:0,hasMore:false,ready:false,loading:false,quiet:false,writing:false,
    sequence:0,error:'',success:''
  }},
  computed:{busy(){return this.loading||this.writing}},
  created(){
    this.load(this.page)
    this.timer=setInterval(()=>{if(!document.hidden&&!this.busy&&!this.error)this.load(this.page,true)},30000)
  },
  beforeDestroy(){clearInterval(this.timer);this.sequence++},
  methods:{
    time:t=>t.slice(0,16).replace('T',' '),
    filter(category,unread){
      this.category=category;this.unread=unread
      this.items=[];this.ready=false;this.hasMore=false;this.page=1
      this.load(1)
    },
    countsFrom(data){
      this.total=data.total;this.counts=data.byCategory;this.throughId=data.throughId
      this.$emit('count',data.total)
    },
    async load(page,quiet=false){
      const seq=++this.sequence
      this.loading=true;this.quiet=quiet;this.error='';this.success=''
      try{
        const query=new URLSearchParams({page,unreadOnly:this.unread})
        if(this.category)query.set('category',this.category)
        const data=await api('/notifications?'+query)
        if(seq!==this.sequence)return
        if(page>1&&!data.items.length)return this.load(1)
        this.items=data.items;this.hasMore=data.hasMore;this.page=page;this.ready=true
        this.countsFrom(data)
        if(!quiet)this.$el.closest('dialog')?.scrollTo(0,0)
      }catch(e){if(seq===this.sequence)this.error=e.message}
      finally{if(seq===this.sequence)this.loading=false}
    },
    async all(){
      if(this.busy)return
      this.writing=true;this.error=''
      try{
        const data=await api('/notifications/read-all','POST',{throughId:this.throughId})
        if(this._isDestroyed)return
        this.countsFrom(data)
        if(this.unread)this.items=[]
        else this.items=this.items.map(n=>({...n,readAt:true}))
        await this.load(1)
        this.success='已将 '+data.updatedCount+' 条消息标为已读'
      }catch(e){this.error=e.message}finally{this.writing=false}
    },
    async read(n){
      if(this.writing)return
      this.sequence++;this.loading=false;this.quiet=false;this.writing=true;this.error='';this.success=''
      try{
        const data=await api('/notifications/'+n.id+'/read','POST')
        if(this._isDestroyed)return
        this.countsFrom(data)
        this.$set(n,'readAt',data.readAt)
        this.$emit('jump',n,{page:this.page,category:this.category,unread:this.unread})
      }catch(e){this.error=e.message}finally{this.writing=false}
    }
  }
}
</script>
