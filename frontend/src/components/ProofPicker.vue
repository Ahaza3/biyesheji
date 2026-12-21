<template>
  <div class="proof-picker">
    <label class="attach-proof">
      <i class="el-icon-picture-outline"></i> 添加图片
      <input type="file" multiple accept="image/jpeg,image/png" aria-label="图片凭证" :disabled="busy" @change="add">
    </label>
    <span class="meta">JPG / PNG · 每张不超过 5 MB</span>
    <div v-if="pictures.length" class="proof-images">
      <button v-for="(p,i) in pictures" :key="p.url" type="button" :disabled="busy"
        :aria-label="'移除图片 '+(i+1)" @click="remove(i)">
        <img :src="p.url" alt=""><i class="el-icon-close"></i>
      </button>
    </div>
    <p v-if="warning" role="alert">{{warning}}</p>
  </div>
</template>
<script>
import {upload} from '../api/client'
export default {
  props:['busy'],
  data:()=>({pictures:[],warning:''}),
  beforeDestroy(){this.pictures.forEach(p=>URL.revokeObjectURL(p.url))},
  methods:{
    add(e){
      this.warning=''
      for(const file of e.target.files){
        if(!['image/png','image/jpeg'].includes(file.type)||file.size>5*1024*1024){
          this.warning='已跳过不符合格式或大小要求的图片'
          continue
        }
        this.pictures.push({file,url:URL.createObjectURL(file),key:null})
      }
      e.target.value=''
    },
    remove(i){URL.revokeObjectURL(this.pictures.splice(i,1)[0].url)},
    async uploadAll(purpose){
      for(const p of this.pictures)if(!p.key)p.key=await upload(p.file,purpose)
      return this.pictures.map(p=>p.key)
    }
  }
}
</script>
