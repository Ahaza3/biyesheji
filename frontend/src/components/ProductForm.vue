<template>
  <section>
    <h2>{{draft.id?'编辑商品':'发布闲置'}}</h2>
    <div v-if="draft.auditStatus==='BLOCKED'" class="review-note">
      <b>请按审核意见修改，保存后单独送审</b>
      <p class="desc">{{draft.auditReason}}</p>
    </div>
    <form @submit.prevent="save">
      <div class="publish-grid">
        <div>
          <h3><i class="el-icon-edit-outline"></i> 商品信息</h3>
          <label>商品标题<input v-model.trim="draft.title" required maxlength="120"></label>
          <div class="pair">
            <label>分类<select v-model="draft.categoryId" required><option disabled value="">请选择</option>
              <option v-for="c in categories" :value="c.id" :key="c.id">{{c.name}}</option></select></label>
            <label>价格（元）<input v-model="draft.price" type="number" min="0" max="99999999.99" step=".01" required></label>
            <label>成色<select v-model="draft.conditionCode"><option v-for="c in conditions" :key="c">{{c}}</option></select></label>
          </div>
          <label v-if="draft.categoryId==='2'">版次<input v-model="draft.edition" maxlength="80"></label>
          <template v-if="draft.categoryId==='1'">
            <label>型号<input v-model="draft.model" maxlength="80"></label>
            <label>故障说明<input v-model="draft.faultText"></label>
          </template>
          <label>描述<textarea v-model.trim="draft.description" required maxlength="10000"></textarea></label>
        </div>
        <div>
          <h3><i class="el-icon-picture-outline"></i> 商品图片 <span class="counter">已选 {{draft.imageKeys.length}} 张</span></h3>
          <label class="upload-area" :class="{dragging}" @dragover.prevent="dragging=true" @dragleave="dragging=false" @drop.prevent="drop">
            <i class="el-icon-picture-outline"></i>
            {{uploading||'点击或拖入商品图片'}}
            <small>首张为封面 · JPG / PNG · 每张不超过 5 MB</small>
            <input aria-label="商品图片" type="file" multiple accept="image/png,image/jpeg" @change="add" :disabled="busy">
          </label>
          <div class="thumbs"><div v-for="(key,i) in draft.imageKeys" :key="key"><span v-if="i===0" class="cover-tag">封面</span>
            <photo :item="{coverKey:key}"/><button v-if="i" type="button" :disabled="busy" @click="draft.imageKeys.unshift(...draft.imageKeys.splice(i,1))">设为封面</button><button type="button" :disabled="busy" @click="draft.imageKeys.splice(i,1)">移除</button>
          </div></div>
        </div>
      </div>
      <h3 class="meeting-heading"><i class="el-icon-location-outline"></i> 面交安排 <span class="counter">北京时间</span></h3>
      <label>面交区域<input required v-model.trim="draft.area" placeholder="如图书馆南门" maxlength="100"></label>
      <div v-for="(slot,i) in draft.slots" :key="'slot'+i" class="slot meetup-row" ref="meetups" @input="error=''">
        <label>地点 {{i+1}}<input required v-model="slot.place" maxlength="160"></label>
        <label>开始<input required type="datetime-local" v-model="slot.startAt"></label>
        <label>结束<input required type="datetime-local" v-model="slot.endAt"></label>
        <button type="button" class="link" :aria-label="'移除时段 '+(i+1)" @click="draft.slots.splice(i,1);error=''">移除</button>
      </div>
      <div class="slot-tools">
        <button type="button" class="link" @click="addSlot(false)">＋ 添加面交时段</button>
        <button v-if="!draft.slots.length" type="button" class="link" @click="addSlot(true)">明天 17:00–18:00</button>
      </div>
      <div class="save-row">
        <span v-if="error" role="alert">{{error}}</span>
        <small v-else>{{draft.slots.length?draft.slots.length+' 个面交时段':'未设置时段，暂不可预约'}}</small>
        <button class="primary" :disabled="busy">{{busy?'处理中…':draft.id?'保存修改':'确认发布'}}</button>
      </div>
    </form>
  </section>
</template>
<script>
import Photo from './Photo.vue'
import {api,upload,serverNow,beijingTime} from '../api/client'
export default {
  components:{Photo},props:['product','categories','conditions'],
  data(){return {draft:this.product?JSON.parse(JSON.stringify(this.product)):{
    title:'',price:'',categoryId:'',conditionCode:'9成新',area:'',description:'',imageKeys:[],slots:[]
  },busy:false,uploading:'',dragging:false,error:''}},
  created(){this.initial=JSON.stringify(this.draft)},
  methods:{
    canLeave(){
      return !this.busy&&(JSON.stringify(this.draft)===this.initial||window.confirm('尚未保存商品，确定放弃修改吗？'))
    },
    addSlot(tomorrow){
      const date=new Date(serverNow()+(24+8)*3600000).toISOString().slice(0,10)
      this.draft.slots.push({place:this.draft.area,startAt:tomorrow?date+'T17:00':'',endAt:tomorrow?date+'T18:00':''})
      this.$nextTick(()=>this.$refs.meetups?.at(-1)?.querySelector('input')?.focus())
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
      try{
        let n=0
        for(const file of files){
          this.uploading='正在上传 '+(++n)+' / '+files.length
          this.draft.imageKeys.push(await upload(file,'PRODUCT'))
        }
      }catch(err){this.error=err.message}
      finally{this.busy=false;this.uploading=''}
    },
    async save(){
      if(this.busy)return
      this.error=''
      if(!this.draft.imageKeys.length){this.error='请至少上传一张图片';return}
      this.busy=true
      const id=this.draft.id
      try{
        const fields=['title','categoryId','price','description','area','conditionCode','imageKeys','slots','version','model','edition','faultText']
        const body=Object.fromEntries(fields.map(k=>[k,this.draft[k]]))
        if(id && JSON.stringify(this.product.slots)===JSON.stringify(body.slots))delete body.slots
        const invalid=body.slots?.findIndex(s=>beijingTime(s.startAt)<=serverNow()||beijingTime(s.endAt)<=beijingTime(s.startAt))
        if(invalid>=0){
          this.error='时段 '+(invalid+1)+' 请选未来时间，结束须晚于开始'
          const row=this.$refs.meetups[invalid]
          const index=beijingTime(body.slots[invalid].startAt)<=serverNow()?0:1
          row.querySelectorAll('[type=datetime-local]')[index].focus()
          row.scrollIntoView({block:'center'})
          return
        }
        if(id && body.slots && this.product.slots.some(old=>!body.slots.some(s=>s.id===old.id)) &&
          !window.confirm('保存将移除未保留的面交时段，是否继续？'))return
        await api(id?'/products/'+id:'/products',id?'PATCH':'POST',body)
        this.$emit('saved')
      }catch(err){this.error=err.message}finally{this.busy=false}
    }
  }
}
</script>
