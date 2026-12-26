from pathlib import Path
import os,subprocess,tempfile
here=Path(__file__).resolve().parent
src=here.parents[1]/'src/main/java/com/thelasttrain/audio'
java=Path(os.environ.get('JAVA_HOME','C:/Program Files/Java/jdk-21'))/'bin'
with tempfile.TemporaryDirectory(dir=here) as tmp:
    subprocess.run([java/'javac','--release','21','-d',tmp,here/'AudioTest.java',
                    src/'Mix.java',src/'TransmissionQueue.java',src/'RadioFilter.java'],check=True)
    subprocess.run([java/'java','-cp',tmp,'AudioTest'],check=True)
