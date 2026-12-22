<template>
<section class="case public-reviews">
  <h2>{{profile.nickname}} 的评价</h2>
  <div class="credit-roles" aria-label="按被评价人的交易身份筛选" role="group">
    <button v-for="(label,key) in roles" :key="key" :aria-pressed="role===key"
      @click="load(key,1)">
      {{label}}
      <template v-if="credit(key).count">
        <strong>{{credit(key).average}} 分</strong>{{credit(key).count}} 条
      </template>
      <strong v-else>暂无评价</strong>
    </button>
  </div>
  <p class="mail-empty" role="status" v-if="busy">正在读取公开评价…</p>
  <p role="alert" v-else-if="error">{{error}} <button class="link" @click="load(role,page)">重新加载</button></p>
  <template v-else>
    <p v-if="!items.length" class="mail-empty">{{page>1?'本页暂无评价，请返回上一页。':'该身份下还没有公开评价。'}}</p>
    <article class="feedback-entry" v-for="r in items" :key="r.id">
      <div class="review-heading">
        <div class="review-author">
          <img v-if="r.avatarUrl" :src="r.avatarUrl" class="face" alt="">
          <span v-else class="face">{{r.nickname.slice(0,1)}}</span>
          <div><b>{{r.nickname}}</b><small>来自{{r.recipientRole==='SELLER'?'买家':'卖家'}} · {{time(r.publishedAt)}}</small></div>
        </div>
        <span class="review-stars" role="img" :aria-label="r.stars+' 星'">{{'★'.repeat(r.stars)}}</span>
      </div>
      <div class="review-keywords"><span v-for="(tag,i) in keys(r.tags)" :key="i">{{tag}}</span></div>
      <p v-if="r.body">{{r.body}}</p>
    </article>
    <div class="panel-actions" v-if="page>1||hasMore">
      <button class="link" :disabled="page===1" @click="load(role,page-1)">上一页</button>
      第 {{page}} 页
      <button class="link" :disabled="!hasMore" @click="load(role,page+1)">下一页</button>
    </div>
  </template>
</section>
</template>
<script>
import {time,keys} from './community'
import {api} from '../api/client'
export default {
  props:['profile'],
  data:()=>({role:'',roles:{'':'综合',BUYER:'作为买家',SELLER:'作为卖家'},items:[],page:1,hasMore:false,revision:0,busy:false,error:''}),
  created(){this.load('',1)},
  beforeDestroy(){this.revision++},
  methods:{
    time,keys,
    credit(key){return this.profile.credit[key.toLowerCase()||'overall']},
    async load(role,page){
      const rev=++this.revision
      this.busy=true;this.error='';this.items=[];this.role=role;this.page=page
      this.$el?.closest('dialog')?.scrollTo(0,0)
      const query=new URLSearchParams({page,includeCredit:true})
      if(role)query.set('recipientRole',role)
      try{
        const result=await api('/users/'+this.profile.id+'/reviews?'+query)
        if(rev!==this.revision)return
        this.items=result.items;this.hasMore=result.hasMore
        this.$emit('credit',result.credit)
      }catch(e){if(rev===this.revision)this.error=e.message}
      finally{if(rev===this.revision)this.busy=false}
    }
  }
}
</script>
