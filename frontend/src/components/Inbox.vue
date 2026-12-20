<template>
<section class="case">
  <h2>消息中心 · {{total}} 未读</h2>
  <div class="pair">
    <select v-model="category" @change="load(1)" aria-label="消息分类"><option value="">全部分类</option>
      <option v-for="c in ['TRADE','INTERACTION','AUDIT','SYSTEM']" :key="c" :value="c">{{labels[c]}}</option>
    </select>
    <label><input type="checkbox" v-model="unread" @change="load(1)">仅未读</label>
  </div>
  <button class="link" @click="load(1)">刷新</button>
  <button class="link" :disabled="busy||!total" @click="all">全部已读</button>
  <button class="order-row" v-for="n in items" :key="n.id" @click="read(n)">
    <b v-if="!n.readAt" class="dot">● </b>{{n.title}}
    <small>{{labels[n.category]}} · {{time(n.createdAt)}}</small>{{n.body}}
  </button>
  <p v-if="!busy&&!items.length">暂无消息</p>
  <button class="link" v-if="page>1" @click="load(page-1)">上一页</button>
  <button class="link" v-if="items.length===20" @click="load(page+1)">下一页</button>
  <p role="alert" v-if="error">{{error}}</p>
</section>
</template>
<script>
import {actions} from './community'
import {api} from '../api/client'
export default {
  mixins:[actions],data:()=>({items:[],page:1,total:0,throughId:0,category:'',unread:false}),
  created(){this.load(1);this.timer=setInterval(()=>{if(!document.hidden)this.load(this.page)},30000)},
  beforeDestroy(){clearInterval(this.timer)},
  methods:{
    async fetchPage(page){
      const data=await api('/notifications?page='+page+'&unreadOnly='+this.unread+(this.category?'&category='+this.category:''))
      this.page=page;this.items=data.items;this.total=data.total;this.throughId=data.throughId
      this.$emit('count',data.total)
    },
    load(page){this.run(()=>this.fetchPage(page))},
    all(){this.run(async()=>{
      await api('/notifications/read-all','POST',{throughId:this.throughId})
      await this.fetchPage(1)
    })},
    read(n){this.run(async()=>{
      const data=await api('/notifications/'+n.id+'/read','POST')
      this.$emit('count',data.total);this.$emit('jump',n)
    })}
  }
}
</script>
