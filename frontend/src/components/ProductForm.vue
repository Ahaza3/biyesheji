<template>
  <section>
    <h2>{{draft.id?'编辑商品':'发布闲置'}}</h2>
    <form @submit.prevent="save">
      <label>商品标题<input v-model.trim="draft.title" required maxlength="120"></label>
      <div class="pair">
        <label>分类<select v-model="draft.categoryId" required><option disabled value="">请选择</option>
          <option v-for="c in categories" :value="c.id" :key="c.id">{{c.name}}</option></select></label>
        <label>价格（元）<input v-model="draft.price" type="number" min="0" max="99999999.99" step=".01" required></label>
      </div>
      <div class="pair">
        <label>成色<select v-model="draft.conditionCode"><option v-for="c in conditions" :key="c">{{c}}</option></select></label>
        <label>面交区域<input required v-model.trim="draft.area" maxlength="100"></label>
      </div>
      <label v-if="draft.categoryId==='2'">版次<input v-model="draft.edition" maxlength="80"></label>
      <template v-if="draft.categoryId==='1'">
        <label>型号<input v-model="draft.model" maxlength="80"></label>
        <label>故障说明<input v-model="draft.faultText"></label>
      </template>
      <label>描述<textarea v-model.trim="draft.description" required maxlength="10000"></textarea></label>
      <label class="upload-area" :class="{dragging}" @dragover.prevent="dragging=true" @dragleave="dragging=false" @drop.prevent="drop">
        <i class="el-icon-picture-outline"></i>
        {{busy?'正在处理…':'点击或拖入商品图片'}}
        <small>首张为封面 · JPG / PNG · 每张不超过 5 MB</small>
        <input aria-label="商品图片" type="file" multiple accept="image/png,image/jpeg" @change="add" :disabled="busy">
      </label>
      <div class="thumbs"><div v-for="(key,i) in draft.imageKeys" :key="i">
        <photo :item="{coverKey:key}"/><button v-if="i" type="button" @click="draft.imageKeys.unshift(...draft.imageKeys.splice(i,1))">设为封面</button><button type="button" @click="draft.imageKeys.splice(i,1)">移除</button>
      </div></div>
      <div v-for="(slot,i) in draft.slots" :key="'slot'+i" class="slot">
        <label>面交地点<input required v-model="slot.place" maxlength="160"></label>
        <label>开始（北京时间）<input required type="datetime-local" v-model="slot.startAt"></label>
        <label>结束（北京时间）<input required type="datetime-local" v-model="slot.endAt"></label>
        <button type="button" class="link" @click="draft.slots.splice(i,1)">移除此时段</button>
      </div>
      <button type="button" class="link" @click="draft.slots.push({place:draft.area,startAt:'',endAt:''})">＋ 添加面交时段</button>
      <small v-if="!draft.slots.length">未设置时段，暂不可预约。</small>
      <div class="save-row">
        <span v-if="error" role="alert">{{error}}</span>
        <small v-else>{{draft.imageKeys.length}} 张图片 · {{draft.slots.length}} 个面交时段</small>
        <button class="primary" :disabled="busy">{{draft.id?'保存修改':'确认发布'}}</button>
      </div>
    </form>
  </section>
</template>
<script>
import Photo from './Photo.vue'
import {api,upload} from '../api/client'
export default {
  components:{Photo},props:['product','categories','conditions'],
  data(){return {draft:this.product?JSON.parse(JSON.stringify(this.product)):{
    title:'',price:'',categoryId:'',conditionCode:'9成新',area:'',description:'',imageKeys:[],slots:[]
  },busy:false,dragging:false,error:''}},
  created(){this.initial=JSON.stringify(this.draft)},
  methods:{
    canLeave(){
      return !this.busy&&(JSON.stringify(this.draft)===this.initial||window.confirm('尚未保存商品，确定放弃修改吗？'))
    },
    drop(e){
      this.dragging=false
      if(!this.busy)this.addFiles(e.dataTransfer.files)
    },
    async add(e){
      await this.addFiles(e.target.files)
      e.target.value=''
    },
    async addFiles(files){
      this.busy=true
      this.error=''
      try{for(const file of files)this.draft.imageKeys.push(await upload(file,'PRODUCT'))}
      catch(err){this.error=err.message}
      finally{this.busy=false}
    },
    async save(){
      if(!this.draft.imageKeys.length){this.error='请至少上传一张图片';return}
      this.busy=true
      const id=this.draft.id
      try{
        const fields=['title','categoryId','price','description','area','conditionCode','imageKeys','slots','version','model','edition','faultText']
        const body=Object.fromEntries(fields.map(k=>[k,this.draft[k]]))
        if(id && JSON.stringify(this.product.slots)===JSON.stringify(body.slots))delete body.slots
        if(id && body.slots && this.product.slots.some(old=>!body.slots.some(s=>s.id===old.id)) &&
          !window.confirm('保存将移除未保留的面交时段，是否继续？'))return
        await api(id?'/products/'+id:'/products',id?'PATCH':'POST',body)
        this.$emit('saved')
      }catch(err){this.error=err.message}finally{this.busy=false}
    }
  }
}
</script>
