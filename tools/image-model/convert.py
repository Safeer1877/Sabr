"""Rebuilds the ONNX image model op by op in TensorFlow and writes the TFLite file Sabr ships.

NCHW is kept throughout, with NHWC only around convolutions, so every step can be compared with the
original. Usage: python convert.py xs.onnx image-shield.tflite
"""
import sys
import onnx,numpy as np,tensorflow as tf
from onnx import numpy_helper as nh
from onnxsim import simplify
m=onnx.load(sys.argv[1]); m,ok=simplify(m,overwrite_input_shapes={'image':[1,3,224,224]}); assert ok
init={t.name:nh.to_array(t) for t in m.graph.initializer}
A=lambda n:{a.name:onnx.helper.get_attribute_value(a) for a in n.attribute}
nhwc=lambda x:tf.transpose(x,[0,2,3,1]); nchw=lambda x:tf.transpose(x,[0,3,1,2])
prod={n.output[0]:n for n in m.graph.node}; cons={}
for n in m.graph.node:
    for i in n.input: cons.setdefault(i,[]).append(n)
gelu={}  # final output of x/sqrt2 -> erf -> +1 -> *x -> *0.5 (any operand order) maps to x
for n in m.graph.node:
    if n.op_type!='Erf': continue
    x=[i for i in prod[n.input[0]].input if i not in init][0]; k=n; 
    scale=float(np.prod([init[i] for i in prod[n.input[0]].input if i in init])); pre=prod[n.input[0]].op_type
    assert abs((scale if pre=='Div' else 1/scale)-2**.5)<1e-4,(pre,scale)
    k=cons[n.output[0]][0]; assert k.op_type=='Add'
    k=cons[k.output[0]][0]; assert k.op_type=='Mul'
    nx=cons[k.output[0]][0]; assert nx.op_type=='Mul'
    consts=[float(init[i].reshape(-1)[0]) for q in (k,nx) for i in q.input if i in init and init[i].size==1]
    assert consts==[.5] and x in list(k.input)+list(nx.input),(consts,x)
    gelu[nx.output[0]]=x
def run(img_nhwc):
    v={k:tf.constant(a) for k,a in init.items()}; c=lambda k:init[k] if k in init else None
    v['image']=nchw(img_nhwc)
    for n in m.graph.node:
        if n.output[0] in gelu: v[n.output[0]]=tf.nn.gelu(v[gelu[n.output[0]]],approximate=False); continue
        a=A(n); x=[v[i] if i else None for i in n.input]; t=n.op_type
        if t=='Conv':
            w=init[n.input[1]].transpose(2,3,1,0); g=a.get('group',1); p=a.get('pads',[0]*4); s=a.get('strides',[1,1])
            h=nhwc(x[0]); 
            if any(p): h=tf.pad(h,[[0,0],[p[0],p[2]],[p[1],p[3]],[0,0]])
            if g==1: h=tf.nn.conv2d(h,w,s,'VALID')
            else:
                assert g==w.shape[3] and w.shape[2]==1; h=tf.nn.depthwise_conv2d(h,w.transpose(0,1,3,2),[1,*s,1],'VALID')
            if len(x)>2: h=h+x[2]
            r=nchw(h)
        elif t=='BatchNormalization': 
            sh=[1,-1]+[1]*(len(x[0].shape)-2); e=a.get('epsilon',1e-5); k=init[n.input[1]]/np.sqrt(init[n.input[4]]+e)
            r=x[0]*k.reshape(sh).astype('f')+(init[n.input[2]]-init[n.input[3]]*k).reshape(sh).astype('f')
        elif t=='Gemm': r=tf.matmul(x[0],init[n.input[1]].T if a.get('transB') else x[1])+x[2]
        elif t=='Mul': r=x[0]*x[1]
        elif t=='Add': r=x[0]+x[1]
        elif t=='Sub': r=x[0]-x[1]
        elif t=='Div': r=x[0]/x[1]
        elif t=='MatMul': r=tf.matmul(x[0],x[1])
        elif t=='Erf': r=x[0]
        elif t=='Gelu': r=tf.nn.gelu(x[0],approximate=False)
        elif t=='Relu': r=tf.nn.relu(x[0])
        elif t=='Clip': r=tf.maximum(x[0],x[1]) if len(x)<3 or x[2] is None else tf.clip_by_value(x[0],x[1],x[2])
        elif t in('ReduceL2','ReduceSum','ReduceMean'):
            ax=init[n.input[1]].tolist() if len(x)>1 else a['axes']; k=bool(a.get('keepdims',1))
            r={'ReduceSum':tf.reduce_sum,'ReduceMean':tf.reduce_mean,'ReduceL2':lambda z,q,keepdims:tf.sqrt(tf.reduce_sum(z*z,q,keepdims=keepdims))}[t](x[0],ax,keepdims=k)
        elif t=='Expand': r=x[0]*tf.ones(init[n.input[1]].tolist())
        elif t=='Reshape': r=tf.reshape(x[0],[d if d else x[0].shape[i] for i,d in enumerate(init[n.input[1]].tolist())])
        elif t=='Transpose': r=tf.transpose(x[0],a['perm'])
        elif t=='Concat': r=tf.concat(x,a['axis'])
        elif t=='Softmax': r=tf.nn.softmax(x[0],a.get('axis',-1))
        elif t=='Identity': r=x[0]
        else: raise SystemExit('op '+t)
        v[n.output[0]]=r
    return v[m.graph.output[0].name]
f = tf.function(run, input_signature=[tf.TensorSpec([1, 224, 224, 3], tf.float32, name='image')]).get_concrete_function()
converter = tf.lite.TFLiteConverter.from_concrete_functions([f])
converter.optimizations = [tf.lite.Optimize.DEFAULT]  # 8-bit weights, float activations
converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS]
with open(sys.argv[2], 'wb') as out:
    out.write(converter.convert())
