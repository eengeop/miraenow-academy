package kr.miraenow.management;

import java.sql.*;
import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Component
class StaffDirectory {
    static final List<DemoController.Account> DEMO=List.of(
        new DemoController.Account("owner","가상 원장","OWNER",null),
        new DemoController.Account("manager-a","A학원 가상 실장","MANAGER","a"),
        new DemoController.Account("teacher-b","B학원 가상 선생님","TEACHER","b"),
        new DemoController.Account("teacher-minseong-a","민성T · 가상 A학원","TEACHER","a"),
        new DemoController.Account("teacher-dohyeong-a","도형T · 가상 A학원","TEACHER","a"),
        new DemoController.Account("teacher-seona-a","선아T · 가상 A학원","TEACHER","a"));
    private final StateStorage storage;
    final AuthSettings settings;
    StaffDirectory(StateStorage storage,AuthSettings settings){
        this.storage=storage;this.settings=settings;
        if(settings.real())bootstrap();
    }
    private void bootstrap(){
        if(settings.initialOwnerUserId().isBlank())return;
        try(var c=storage.connection()){
            c.setAutoCommit(false);
            // Serializes first-owner provisioning; never promotes an existing member silently.
            try(var lock=c.prepareStatement("SELECT pg_advisory_xact_lock(hashtext(?))")){
                lock.setString(1,"miraenow-staff:"+settings.namespace());lock.execute();
            }
            try(var check=c.prepareStatement("SELECT count(*) FROM miraenow_private.staff_accounts WHERE namespace=?")){
                check.setString(1,settings.namespace());var rows=check.executeQuery();rows.next();
                if(rows.getInt(1)==0)try(var insert=c.prepareStatement("INSERT INTO miraenow_private.staff_accounts(namespace,auth_user_id,account_id,display_name,role,teaching_assignment) VALUES(?,?,'owner','원장님','OWNER','원장님')")){
                    insert.setString(1,settings.namespace());insert.setObject(2,UUID.fromString(settings.initialOwnerUserId()));insert.executeUpdate();
                }
            }
            c.commit();
        }catch(SQLException e){throw new IllegalStateException("초기 직원 계정 설정을 확인하세요.");}
    }
    DemoController.Account byUser(String userId){
        try{UUID.fromString(userId);}catch(Exception e){throw denied();}
        return query("auth_user_id",UUID.fromString(userId));
    }
    // Server-side OAuth completion/command posting must recheck active membership without trusting request headers.
    DemoController.Account integrationAccount(String accountId){return settings.real()?query("account_id",accountId):demo(accountId);}
    DemoController.Account byAccount(String accountId){
        if(!settings.real())return demo(accountId);
        var attributes=org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if(attributes instanceof org.springframework.web.context.request.ServletRequestAttributes request){
            var cached=request.getRequest().getAttribute(StaffAccountResolver.CURRENT);
            if(cached instanceof DemoController.Account account&&account.id().equals(accountId))return account;
            throw denied();
        }
        return query("account_id",accountId);
    }
    static DemoController.Account demo(String id){return DEMO.stream().filter(a->a.id().equals(id)).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED,"계정을 확인하세요."));}
    private DemoController.Account query(String column,Object value){
        try(var c=storage.connection();var s=c.prepareStatement("SELECT account_id,display_name,role,academy_id,teaching_assignment FROM miraenow_private.staff_accounts WHERE namespace=? AND "+column+"=? AND enabled=true")){
            s.setString(1,settings.namespace());s.setObject(2,value);
            try(var r=s.executeQuery()){
                if(!r.next())throw denied();
                return new DemoController.Account(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5));
            }
        }catch(SQLException e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"직원 권한을 확인하지 못했습니다. 잠시 후 다시 시도해 주세요.");}
    }
    private static ResponseStatusException denied(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"등록된 직원만 이용할 수 있습니다. 원장님에게 계정 등록을 요청하세요.");}
}
