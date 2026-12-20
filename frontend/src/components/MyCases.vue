<template>
<section class="case">
  <h2>我的审核</h2>
  <div class="tabs">
    <button @click="load('reports',1)" :aria-pressed="tab==='reports'">举报记录</button>
    <button @click="load('penalties',1)" :aria-pressed="tab==='penalties'">处罚与申诉</button>
  </div>
  <article class="slot" v-for="r in rows" :key="r.id">
    <template v-if="tab==='reports'">
      <b>{{labels[r.type]}} · {{labels[r.result||r.status]}}</b>
      <small>#{{r.id}} · {{time(r.createdAt)}}</small>{{r.description}}
      <p v-if="r.reason">处理意见 · {{r.reason}}</p>
    </template>
    <template v-else>
      <b>{{labels[r.currentType]}} {{r.revokedAt?'（已撤销）':''}}</b>
      <small>#{{r.id}} · {{time(r.startsAt)}} {{r.endsAt?'至 '+time(r.endsAt):''}}</small>
      {{r.reason}}
      <p v-if="r.decision==='REDUCE'">原处罚 · {{labels[r.originalType]}} {{r.originalDays?r.originalDays+' 天':''}}</p>
      <p v-if="r.appealId">申诉 · {{r.appealReason}}<br>{{labels[r.decision||r.status]}} {{r.opinion}}</p>
      <details v-else><summary @click="active=r.id;reason=''">申诉（限一次）</summary>
        <form v-if="active===r.id" @submit.prevent="appeal(r.id,$event)">
          <label>申诉理由<textarea required v-model.trim="reason" maxlength="2000"></textarea></label>
          <label>选传图片<input type="file" name="proof" multiple accept="image/png,image/jpeg"></label>
          <button class="primary" :disabled="busy">提交申诉</button>
        </form>
      </details>
    </template>
  </article>
  <p v-if="!busy&&!rows.length">暂无记录</p>
  <button v-if="page>1" class="link" @click="load(tab,page-1)">上一页</button>
  <button v-if="rows.length===20" class="link" @click="load(tab,page+1)">下一页</button>
  <p role="alert" v-if="error">{{error}}</p>
</section>
</template>
<script>
import {actions} from './community'
import {api,upload} from '../api/client'
export default {
  mixins:[actions],props:['target'],data:()=>({rows:[],page:1,active:null,reason:'',tab:'reports'}),
  created(){this.load(this.target?.targetType==='PENALTY'?'penalties':'reports',1,this.target?.targetId)},
  methods:{
    load(tab,page,id){this.run(async()=>{
      const rows=await api('/me/'+tab+(id?'/'+id:'?page='+page))
      this.tab=tab;this.page=page;this.rows=id?[rows]:rows;this.active=null
    })},
    appeal(id,e){this.run(async()=>{
      const imageKeys=[]
      for(const file of e.target.elements.proof.files)imageKeys.push(await upload(file,'APPEAL'))
      await api('/penalties/'+id+'/appeals','POST',{reason:this.reason,imageKeys})
      this.rows=[await api('/me/penalties/'+id)]
    })}
  }
}
</script>
