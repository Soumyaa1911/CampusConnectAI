import axios from 'axios';
export const api=axios.create({baseURL:import.meta.env.VITE_API_URL||'/api',timeout:20000});
api.interceptors.request.use(config=>{const token=sessionStorage.getItem('campus-token');if(token)config.headers.Authorization='Bearer '+token;return config});
api.interceptors.response.use(r=>r,e=>{if(e.response?.status===401&&!e.config?.url?.includes('/auth/')){sessionStorage.removeItem('campus-token');sessionStorage.removeItem('campus-user');window.location.assign('/login')}return Promise.reject(e)});
export const errorMessage=e=>e.response?.data?.message||e.message||'Something went wrong. Please try again.';
export const get=path=>api.get(path).then(r=>r.data);
export const pdf=async id=>{const r=await api.get('/events/'+id+'/pdf',{responseType:'blob'});const url=URL.createObjectURL(r.data);const a=document.createElement('a');a.href=url;a.download='event-'+id+'.pdf';a.click();setTimeout(()=>URL.revokeObjectURL(url),2000)};
