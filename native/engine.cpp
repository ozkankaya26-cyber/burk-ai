#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"
#include <atomic>
#include <algorithm>
#include <string>
#include <vector>
#include <functional>
#include <memory>
#include <cstdio>
#include <cstring>
#ifdef __ANDROID__
#include <jni.h>
#else
#include <iostream>
#endif
static std::atomic<bool> stopping{false};
static bool aborted(void*) { return stopping.load(); }
static llama_model *load(const char *path) {
    static bool ready = (llama_backend_init(), true);
    (void)ready;
    auto p = llama_model_default_params();
    p.n_gpu_layers=0; p.use_mmap=true;
    p.progress_callback=[](float,void*) { return !stopping.load(); };
    return llama_model_load_from_file(path,p);
}
static int sample(llama_context *ctx,const llama_vocab *v,int max_out, const std::function<void(const char*,int)>& output) {
    auto *s=llama_sampler_chain_init(llama_sampler_chain_default_params());
    std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> sample(s,llama_sampler_free);
    llama_sampler_chain_add(s,llama_sampler_init_penalties(48,1.08f,0.0f,0.0f));
    llama_sampler_chain_add(s,llama_sampler_init_top_k(30));
    llama_sampler_chain_add(s,llama_sampler_init_top_p(0.9f,1));
    llama_sampler_chain_add(s,llama_sampler_init_temp(0.22f));
    llama_sampler_chain_add(s,llama_sampler_init_dist(42));
    for(int i=0;i<std::min(max_out,160) && !stopping.load();++i) {
        auto token=llama_sampler_sample(s,ctx,-1);
        if(llama_vocab_is_eog(v,token)) return 0;
        char buf[256]; int n=llama_token_to_piece(v,token,buf,sizeof(buf),0,false);
        if(n>0) output(buf,n);
        int rc=llama_decode(ctx,llama_batch_get_one(&token,1));
        if(rc!=0) return stopping.load()?1:-4;
    }
    return stopping.load()?1:0;
}static int run(llama_model *model, const std::string& prompt, int max_out,
               const std::function<void(const char*,int)>& output) {
    if (!model) return -1;
    auto params=llama_context_default_params();
    params.n_ctx=1024; params.n_batch=256; params.n_ubatch=128;
    params.n_threads=4; params.n_threads_batch=4; params.n_seq_max=1;
    std::unique_ptr<llama_context, decltype(&llama_free)> ctx(llama_init_from_model(model,params), llama_free);
    if (!ctx) return -2;
    llama_set_abort_callback(ctx.get(),aborted,nullptr);
    const auto *v=llama_model_get_vocab(model);
    int cap=-llama_tokenize(v,prompt.data(),prompt.size(),nullptr,0,true,true);
    if (cap<=0 || cap>850) return -3;
    std::vector<llama_token> tokens(cap);
    int count=llama_tokenize(v,prompt.data(),prompt.size(),tokens.data(),cap,true,true);
    if(count<=0 || count>850) return -3;
    for(int i=0;i<count;i+=128) {
        if (stopping.load()) return 1;
        int rc=llama_decode(ctx.get(), llama_batch_get_one(tokens.data()+i,std::min(128,count-i)));
        if(rc!=0) return stopping.load()?1:-4;
    }
    return sample(ctx.get(),v,max_out,output);
}

static int vision(const char * weights, const char * projector, const std::string &question,
                  const std::vector<std::string> &files, const std::function<void(const char*,int)>& output) {
    if(files.empty() || files.size()>3) return -6;
    std::unique_ptr<llama_model,decltype(&llama_model_free)> model(load(weights),llama_model_free);
    if(!model) return stopping.load()?1:-1;
    auto cp=mtmd_context_params_default();
    cp.n_threads=4; cp.use_gpu=false; cp.print_timings=false;cp.warmup=false;
    cp.progress_callback=[](float,void*){return !stopping.load();};
    std::unique_ptr<mtmd_context,decltype(&mtmd_free)> mm(mtmd_init_from_file(projector,model.get(),cp),mtmd_free);
    if(!mm) return stopping.load()?1:-2;
    auto params=llama_context_default_params();
    params.n_ctx=1792; params.n_batch=384; params.n_ubatch=96; params.n_threads=4;params.n_threads_batch=4;params.n_seq_max=1;
    std::unique_ptr<llama_context,decltype(&llama_free)> ctx(llama_init_from_model(model.get(),params),llama_free);
    if(!ctx)return -2;
    llama_set_abort_callback(ctx.get(),aborted,nullptr);
    std::vector<mtmd::bitmap_ptr> owned;
    std::vector<const mtmd_bitmap*> inputs;
    std::string prompt="<|im_start|>User:";
    for(const auto& f:files) {
        if(stopping.load())return 1;
        auto w=mtmd_helper_bitmap_init_from_file(mm.get(),f.c_str(),false);
        if(!w.bitmap)return -6;
        owned.emplace_back(w.bitmap);inputs.push_back(w.bitmap);
        prompt+=mtmd_default_marker();
    }
    prompt+="\n"+question+"<end_of_utterance>\nAssistant:";
    const mtmd_input_text text{prompt.c_str(),false,true};
    std::unique_ptr<mtmd_input_chunks,decltype(&mtmd_input_chunks_free)> chunks(mtmd_input_chunks_init(),mtmd_input_chunks_free);
    if(mtmd_tokenize(mm.get(),chunks.get(),&text,inputs.data(),inputs.size())!=0)return -6;
    if(mtmd_helper_get_n_tokens(chunks.get())>1550)return -3;
    llama_pos n=0;
    if(mtmd_helper_eval_chunks(mm.get(),ctx.get(),chunks.get(),0,0,params.n_batch,true,&n)!=0)return stopping.load()?1:-4;
    return sample(ctx.get(),llama_model_get_vocab(model.get()),120,output);
}

#ifdef __ANDROID__
#define BURK(name) Java_com_burk_local_NativeEngine_##name
extern "C" JNIEXPORT jlong JNICALL BURK(open)(JNIEnv *e,jclass,jstring file){
    auto p=e->GetStringUTFChars(file,nullptr); if(!p) return 0;
    auto *m=load(p); e->ReleaseStringUTFChars(file,p);
    return reinterpret_cast<jlong>(m);
}
extern "C" JNIEXPORT jint JNICALL BURK(generate)(JNIEnv *e,jclass,jlong ptr,jbyteArray prompt,jint max,jobject listener){
    const jsize len=e->GetArrayLength(prompt);
    std::string p(len,'\0'); e->GetByteArrayRegion(prompt,0,len,reinterpret_cast<jbyte*>(p.data()));
    jclass cls=e->GetObjectClass(listener);
    auto method=e->GetMethodID(cls,"onBytes","([B)V"); if(!method) return -5;
    return run(reinterpret_cast<llama_model*>(ptr),p,max,[&](const char *b,int n){
        jbyteArray a=e->NewByteArray(n);
        if(!a || e->ExceptionCheck()) {stopping.store(true);return;}
        e->SetByteArrayRegion(a,0,n,reinterpret_cast<const jbyte*>(b));
        e->CallVoidMethod(listener,method,a); e->DeleteLocalRef(a);
        if(e->ExceptionCheck()) stopping.store(true);
    });
}

static std::string jstr(JNIEnv *e,jstring s) {
    const char *p=e->GetStringUTFChars(s,nullptr);if(!p)return {};
    std::string r(p);e->ReleaseStringUTFChars(s,p);return r;
}
extern "C" JNIEXPORT jint JNICALL BURK(vision)(JNIEnv *e,jclass,jstring weights,jstring projector,jbyteArray question,jobjectArray paths,jobject listener){
    std::string w=jstr(e,weights),proj=jstr(e,projector);
    std::vector<std::string> files;
    jsize count=e->GetArrayLength(paths);
    if(count<1 || count>3)return -6;
    for(int i=0;i<count;++i){auto f=(jstring)e->GetObjectArrayElement(paths,i);files.push_back(jstr(e,f));e->DeleteLocalRef(f);}
    jsize len=e->GetArrayLength(question);
    std::string q(len,'\0');e->GetByteArrayRegion(question,0,len,reinterpret_cast<jbyte*>(q.data()));
    jclass cls=e->GetObjectClass(listener);
    auto method=e->GetMethodID(cls,"onBytes","([B)V");if(!method)return -5;
    return vision(w.c_str(),proj.c_str(),q,files,[&](const char *b,int n){
      jbyteArray a=e->NewByteArray(n);
      if(!a || e->ExceptionCheck()){stopping.store(true);return;}
      e->SetByteArrayRegion(a,0,n,reinterpret_cast<const jbyte*>(b));
      e->CallVoidMethod(listener,method,a);e->DeleteLocalRef(a);
      if(e->ExceptionCheck())stopping.store(true);
    });
}
extern "C" JNIEXPORT void JNICALL BURK(cancel)(JNIEnv*,jclass){ stopping.store(true); }
extern "C" JNIEXPORT void JNICALL BURK(resetCancel)(JNIEnv*,jclass){ stopping.store(false); }
extern "C" JNIEXPORT void JNICALL BURK(close)(JNIEnv*,jclass,jlong ptr){ if(ptr) llama_model_free(reinterpret_cast<llama_model*>(ptr)); }
#else
int main(int argc,char**argv) {
    if(argc>=5) {
        std::vector<std::string> files;
        for(int i=4;i<argc;++i)files.push_back(argv[i]);
        int rc=vision(argv[1],argv[2],argv[3],files,[](const char *b,int n){std::cout.write(b,n);std::cout.flush();});
        std::cout<<"\n[rc="<<rc<<"]\n";return rc?1:0;
    }
    if(argc!=2)return 2;
    std::unique_ptr<llama_model,decltype(&llama_model_free)> m(load(argv[1]),llama_model_free);
    if(!m) return 2;
    std::string p;
    while(std::getline(std::cin,p,'\x1e')){
      int rc=run(m.get(),p,144,[](const char *b,int n){std::cout.write(b,n);std::cout.flush();});
      std::cout<<"\n[rc="<<rc<<"]\n"<<std::flush;
      if(rc<0) return 1;
    }
}
#endif
