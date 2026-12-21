<template>
  <ol class="evidence-list">
    <li v-for="(entry,index) in entries" :key="entry.id">
      <small>
        <b>{{buyerId!=null?(entry.authorId===buyerId?'买家':'卖家'):'凭证 '+(index+1)}}</b>
        <time>{{entry.createdAt.slice(0,16).replace('T',' ')}}</time>
      </small>
      <p v-if="entry.body" class="desc">{{entry.body}}</p>
      <div class="proof-images">
        <a v-for="(key,i) in images(entry)" :key="i" :href="'/api/files/'+key" target="_blank" rel="noopener">
          <img :src="'/api/files/'+key" :alt="'凭证图片 '+(i+1)">
        </a>
      </div>
    </li>
  </ol>
</template>
<script>
export default {
  props:['entries','buyerId'],
  methods:{
    images(entry){return typeof entry.imageKeys==='string'?JSON.parse(entry.imageKeys):entry.imageKeys}
  }
}
</script>
