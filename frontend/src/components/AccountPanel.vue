<template>
  <section>
    <form v-if="!me.loggedIn" @submit.prevent="auth">
      <h2>{{register?'注册拾集账号':'登录拾集'}}</h2>
      <p v-if="intent" class="meta">登录并通过校园认证后，{{nextStep}}。</p>
      <label>用户名<input v-model.trim="username" autocomplete="username" required maxlength="64"></label>
      <label>密码<input v-model="password" type="password" :autocomplete="register?'new-password':'current-password'" required minlength="6"></label>
      <p v-if="error" role="alert">{{error}}</p>
      <button class="primary" :disabled="busy">{{register?'注册':'登录'}}</button>
      <button type="button" class="link" @click="register=!register; error='';password=''">{{register?'已有账号，去登录':'注册新账号'}}</button>
    </form>
    <template v-else>
      <h2>{{intent?'模拟校园认证':'个人中心'}}</h2>
      <p v-if="intent" class="meta">{{me.nickname}}，认证后将{{nextStep}}。</p>
      <form v-if="!intent" class="profile-edit" @submit.prevent="save">
        <div class="profile-identity">
          <label class="portrait">
            <img v-if="avatar" :src="'/api/files/'+avatar" alt="">
            <b v-else>{{(nickname||me.nickname).slice(0,1)}}</b>
            <i class="el-icon-camera-solid"></i>
            <input type="file" aria-label="更换头像" accept="image/jpeg,image/png" @change="changeAvatar" :disabled="busy">
          </label>
          <div>
            <strong>{{me.role==='ADMIN'?'管理员':me.verified?'已通过模拟校园认证':'尚未认证'}}</strong>
            <span v-if="me.tradeRestricted" class="restricted"> · 交易受限</span>
            <small>{{avatar!==me.avatarKey?'新头像将在保存后生效':'点击头像更换 · JPG / PNG'}}</small>
          </div>
        </div>
        <label>昵称<input v-model.trim="nickname" maxlength="40" required :disabled="busy"></label>
        <label><span class="counter">{{bio.length}} / 300</span>个人简介<textarea v-model="bio" maxlength="300" rows="3" placeholder="向来逛摊的同学介绍一下自己" :disabled="busy"></textarea></label>
        <small>头像、昵称和简介会公开显示。</small>
        <div class="panel-actions">
          <button :disabled="busy||!dirty" class="primary">{{busy?'处理中…':'保存资料'}}</button>
          <button type="button" class="link" :disabled="busy" @click="logout">退出登录</button>
        </div>
      </form>
      <form v-if="!me.verified && me.role==='USER'" class="verification" @submit.prevent="verify">
        <h3 v-if="!intent">模拟校园认证</h3>
        <small>仅使用演示学籍，例如周禾 · DEMO004</small>
        <label>模拟姓名<input required v-model.trim="realName"></label>
        <label>模拟学号<input required v-model.trim="studentNo"></label>
        <button class="primary" :disabled="busy">提交认证</button>
      </form>
      <p v-if="error" role="alert">{{error}}</p>
    </template>
  </section>
</template>
<script>
import {api,upload} from '../api/client'
export default {
  props:['me','intent'],
  computed:{
    dirty(){return this.me.loggedIn&&(this.nickname!==this.me.nickname||this.avatar!==this.me.avatarKey||this.bio!==(this.me.bio||''))},
    nextStep(){return this.intent==='publish'?'继续发布闲置':'返回商品详情，重新选择面交时段'}},
  data(){return {register:false,username:'',password:'',busy:false,error:'',nickname:this.me.nickname,
    avatar:this.me.avatarKey,bio:this.me.bio||'',studentNo:'',realName:''}},
  methods:{
    canLeave(){
      return !this.busy&&(!this.dirty||window.confirm('个人资料尚未保存，确定放弃修改吗？'))
    },
    async run(action){
      if(this.busy)return
      this.busy=true
      this.error=''
      try{await action()}catch(e){this.error=e.message}finally{this.busy=false}
    },
    auth(){this.run(async()=>{
      const body={username:this.username,password:this.password}
      if(this.register){
        await api('/auth/register','POST',body)
        this.register=false
      }
      this.$emit('changed',await api('/auth/login','POST',body),'登录成功')
    })},
    logout(){if(this.canLeave())this.run(async()=>{
      await api('/auth/logout','POST')
      this.$emit('changed',await api('/me'),'已退出登录')
    })},
    changeAvatar(e){
      const file=e.target.files[0]
      e.target.value=''
      if(file)this.run(async()=>{this.avatar=await upload(file,'AVATAR')})
    },
    save(){this.run(async()=>{
      await api('/me','PATCH',{nickname:this.nickname,bio:this.bio,avatarKey:this.avatar})
      this.$emit('changed',await api('/me'),'资料已更新')
    })},
    verify(){if(this.canLeave())this.run(async()=>{
      this.$emit('changed',await api('/me/verification','POST',{studentNo:this.studentNo,realName:this.realName}),'模拟认证成功')
    })}
  }
}
</script>
