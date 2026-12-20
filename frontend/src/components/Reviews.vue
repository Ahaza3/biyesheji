<template>
<section class="case">
  <h2>{{profile.nickname}} 的评价</h2>
  <div class="tabs"><button v-for="(name,key) in roles" :key="key" :aria-pressed="role===key" :disabled="busy" @click="role=key;load(1)">{{name}}</button></div>
  <p>{{credit.count?credit.average+' 分 · '+credit.count+' 条':'暂无评价'}}</p>
  <article class="slot" v-for="r in items" :key="r.id">
    <img v-if="r.avatarUrl" :src="r.avatarUrl" class="face" alt=""> {{r.nickname}} · {{'★'.repeat(r.stars)}}
    <small>{{time(r.publishedAt)}}　{{keys(r.tags).join(' · ')}}</small>{{r.body}}
  </article>
  <button class="link" v-if="page>1" @click="load(page-1)">上一页</button>
  <button class="link" v-if="items.length===20" @click="load(page+1)">下一页</button>
  <p role="alert" v-if="error">{{error}}</p>
</section>
</template>
<script>
import {actions} from './community'
import {api} from '../api/client'
export default {
  mixins:[actions],props:['profile'],
  data:()=>({role:'',roles:{'':'综合',BUYER:'买家',SELLER:'卖家'},items:[],page:1}),
  computed:{credit(){return this.profile.credit[this.role.toLowerCase()||'overall']}},
  created(){this.load(1)},
  methods:{load(page){this.run(async()=>{
    this.items=await api('/users/'+this.profile.id+'/reviews?page='+page+(this.role?'&recipientRole='+this.role:''))
    this.page=page
  })}}
}
</script>
