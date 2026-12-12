export const userEmail=email=>/^[a-z][^\s@]*@[^\s@]+\.[^\s@]+$/i.test(email);
export const adminEmail=email=>/^[a-z][^\s@]*@[^\s@]+\.[^\s@]+$/i.test(email);
export const strongPassword=p=>p.length>=8&&new TextEncoder().encode(p).length<=72&&/[a-z]/i.test(p)&&/\d/.test(p);
export const normalizeMobileNumber=value=>value.trim().replace(/[\s().-]/g,'');
export const validMobileNumber=value=>/^\+?[1-9]\d{6,14}$/.test(normalizeMobileNumber(value));
export const statusLabel=s=>({OPEN:'Pending',SOLVED:'Solved',EXPIRED:'Expired',UNCLAIMED:'Unclaimed',MATCHED:'Matched',QUEUED:'Queued',SENDING:'Sending',SENT:'Sent',FAILED:'Failed',CANCELLED:'Cancelled'})[s]||s;
