import subprocess,sys,time
questions=["Türkiye’nin başkenti neresi?","Peki hangi bölgede?","İki artı iki kaç eder?","Bugün odamda ne olduğunu görebiliyor musun?"]
intro="Sen Burk adlı bir Türkçe asistansın. Kısa, açık ve doğru cevap ver. Emin değilsen bilmiyorum de.\n\n"
history=[]
with open("build/tests/host-stderr.log","w") as log:
  with subprocess.Popen(sys.argv[1:],stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=log,text=True,encoding="utf-8") as p:
    for q in questions:
      context=""
      for i,(prev,answer) in enumerate(history):
        context+="<start_of_turn>user\n"+(intro if not i else "")+prev[:160]+"<end_of_turn>\n<start_of_turn>model\n"+answer[:200]+"<end_of_turn>\n"
      context+="<start_of_turn>user\n"+(intro if not history else "")+q+"<end_of_turn>\n<start_of_turn>model\n"
      t=time.monotonic()
      p.stdin.write(context+"\x1e");p.stdin.flush()
      ans=[]
      while True:
        line=p.stdout.readline()
        assert line, "engine stopped"
        if line.startswith("[rc="):
          assert line.strip()=="[rc=0]",line
          break
        ans.append(line)
      text="".join(ans).strip()
      assert text,"empty answer"
      history=(history+[(q,text)])[-3:]
      print(f"{time.monotonic()-t:.2f}s {q}: {text}",flush=True)
    p.stdin.close()
    assert p.wait(timeout=15)==0
