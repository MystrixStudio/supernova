import fs from 'node:fs/promises';
import {inflateSync} from 'node:zlib';
import {fileURLToPath} from 'node:url';
import path from 'node:path';
const root=path.dirname(fileURLToPath(import.meta.url));
function png(bytes){
 let w,h,channels;const chunks=[];
 for(let i=8;i<bytes.length;){const n=bytes.readUInt32BE(i),type=bytes.toString('ascii',i+4,i+8),data=bytes.subarray(i+8,i+8+n);if(type==='IHDR'){w=data.readUInt32BE(0);h=data.readUInt32BE(4);if(data[8]!==8||data[12]!==0||![2,6].includes(data[9]))throw Error('Unsupported PNG format');channels=data[9]===6?4:3;}if(type==='IDAT')chunks.push(data);i+=n+12;}
 const raw=inflateSync(Buffer.concat(chunks)),stride=w*channels,pixels=Buffer.alloc(stride*h);
 function paeth(a,b,c){const p=a+b-c,da=Math.abs(p-a),db=Math.abs(p-b),dc=Math.abs(p-c);return da<=db&&da<=dc?a:db<=dc?b:c;}
 for(let y=0;y<h;y++){const filter=raw[y*(stride+1)];for(let x=0;x<stride;x++){const k=y*stride+x,left=x>=channels?pixels[k-channels]:0,up=y?pixels[k-stride]:0,corner=y&&x>=channels?pixels[k-stride-channels]:0;let prediction=0;if(filter===1)prediction=left;else if(filter===2)prediction=up;else if(filter===3)prediction=Math.floor((left+up)/2);else if(filter===4)prediction=paeth(left,up,corner);else if(filter!==0)throw Error('Unsupported PNG filter');pixels[k]=(raw[y*(stride+1)+x+1]+prediction)&255;}}
 return {w,h,channels,pixels};
}
const result={};
for(const name of ['01-sin-luz.png','02-reposo-luz.png','04-compresion-luz.png','06-expansion-luz.png','07-expansion-sin-luz.png','08-expansion-con-luz.png','09-detenida.png']){
 const image=png(await fs.readFile(path.join(root,'run-lighting/screenshots',name)));const sums=[0,0,0];let count=0;
 // Fixed foreground region excludes the sky and star. No resampling or image modification.
 for(let y=350;y<650;y++)for(let x=220;x<1060;x++){const i=(y*image.w+x)*image.channels;for(let c=0;c<3;c++)sums[c]+=image.pixels[i+c];count++;}
 const rgb=sums.map(v=>v/count);result[name]={mean_rgb:rgb,luminance:rgb[0]*.2126+rgb[1]*.7152+rgb[2]*.0722};
}
const base=result['01-sin-luz.png'].luminance,lit=result['06-expansion-luz.png'].luminance;
result.foreground_brightness_ratio=lit/Math.max(.001,base);
result.same_phase_brightness_ratio=result['08-expansion-con-luz.png'].luminance/Math.max(.001,result['07-expansion-sin-luz.png'].luminance);
result.passed=lit>base*1.10&&result.same_phase_brightness_ratio>1.10;
console.log(JSON.stringify(result,null,2));if(!result.passed)process.exitCode=1;
