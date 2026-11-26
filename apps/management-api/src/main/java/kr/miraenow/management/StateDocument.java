package kr.miraenow.management;

import java.nio.file.*;

/** An entire domain aggregate is committed atomically before its in-memory state advances. */
interface StateDocument {
    byte[] read();
    void write(byte[] value);
    default void check() {}

    static StateDocument local(Path file){return new StateDocument(){
        public byte[] read(){
            if(file==null||!Files.exists(file))return null;
            try{return Files.readAllBytes(file);}catch(Exception ignored){throw new IllegalStateException("저장 자료를 읽지 못했습니다. 기존 파일을 보존하고 확인하세요.");}
        }
        public void write(byte[] value){
            if(file==null)return;
            Path temporary=null;
            try{Files.createDirectories(file.toAbsolutePath().getParent());temporary=Files.createTempFile(file.toAbsolutePath().getParent(),"management-",".tmp");Files.write(temporary,value);
                try{Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException ignored){Files.move(temporary,file,StandardCopyOption.REPLACE_EXISTING);}}
            catch(Exception ignored){throw new IllegalStateException("자료를 저장하지 못했습니다. 저장 위치를 확인하세요.");}
            finally{if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(Exception ignored){}}
        }
    };}
}
