// Optional preflight; standard commands remain the deployment entry point.
const {spawnSync}=require('child_process');
const net=require('net');
let failed=false;
for (const [tool,args,check,hint] of [
 ['java',['-version'],s=>/version "1\.8/.test(s),'Install JDK 8 (8u161+) and set JAVA_HOME/PATH.'],
 ['mvn',['-v'],s=>/Apache Maven 3\./.test(s),'Install Maven 3.6+ and add bin to PATH.'],
 ['npm',['-v'],s=>/\d+\.\d+/.test(s),'Install Node.js/npm and add them to PATH.']
]) {
 const result=spawnSync(tool,args,{encoding:'utf8',shell:process.platform==='win32'});
 const output=(result.stdout||'')+(result.stderr||'');
 if(result.status!==0 || !check(output)){console.error(tool+': '+hint);failed=true;}
 else console.log(tool+': OK');
}
const major=Number(process.versions.node.split('.')[0]);
if(major<14){console.error('Node.js 14+ required.');failed=true;}
if(major>=17 && !(process.env.NODE_OPTIONS||'').includes('--openssl-legacy-provider'))console.warn('Umi 3/Webpack 4 build: set NODE_OPTIONS=--openssl-legacy-provider on Node >=17.');
if(!process.env.DB_PASSWORD)console.warn('DB_PASSWORD is empty; configure your database credentials before starting.');
const port=process.env.SERVER_PORT;
if(port){
 if(!/^\d+$/.test(port)||Number(port)<1||Number(port)>65535){console.error('SERVER_PORT must be 1..65535');process.exitCode=1;}
 else {const probe=net.createServer();probe.once('error',e=>{console.error('SERVER_PORT '+port+': '+e.code+'. Stop the occupying service or choose another SERVER_PORT.');process.exitCode=1;});probe.listen(Number(port),process.env.SERVER_ADDRESS||'0.0.0.0',()=>{console.log('SERVER_PORT: available');probe.close();});}
}
process.exitCode=failed?1:(process.exitCode||0);
