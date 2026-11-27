package kr.miraenow.management;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import java.util.function.Predicate;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** OAuth states and encrypted user credentials never appear in API responses. */
@Component
class SlackAccountLinks {
    record Link(String account,String team,String actor,String name,String encryptedToken,String expiresAt) {}
    record Pending(String hash,String account,String expiresAt,boolean claimed) {}
    record Store(List<Link> links,List<Pending> pending) {}
    record Status(boolean configured,boolean connected,String name,String expiresAt) {}
    private final StateDocument document;
    private final SlackOAuthSettings settings;
    private final SlackOAuthClient oauth;
    private final Predicate<String> active;
    private final java.util.function.BiPredicate<String,String> academyAllowed;
    private final Clock clock;
    private final SecureRandom random=new SecureRandom();
    private final JsonMapper json=JsonMapper.builder().build();
    private Store store=new Store(List.of(),List.of());
    @org.springframework.beans.factory.annotation.Autowired
    SlackAccountLinks(StateStorage storage,SlackOAuthSettings settings,SlackOAuthClient oauth,StaffDirectory staff){
        this(storage.document("slack-accounts"),settings,oauth,account->{try{staff.integrationAccount(account);return true;}catch(Exception ignored){return false;}},Clock.systemUTC(),
            (account,academy)->{try{var member=staff.integrationAccount(account);return member.role().equals("OWNER")||academy.equals(member.academyId());}catch(Exception ignored){return false;}});
    }
    SlackAccountLinks(StateDocument document,SlackOAuthSettings settings,SlackOAuthClient oauth,Predicate<String> active,Clock clock){
        this(document,settings,oauth,active,clock,(account,academy)->true);
    }
    SlackAccountLinks(StateDocument document,SlackOAuthSettings settings,SlackOAuthClient oauth,Predicate<String> active,Clock clock,java.util.function.BiPredicate<String,String> academyAllowed){
        this.document=document;this.settings=settings;this.oauth=oauth;this.active=active;this.clock=clock;this.academyAllowed=academyAllowed;
        var bytes=document.read();if(bytes!=null)try{store=json.readValue(bytes,Store.class);if(store.links()==null||store.pending()==null)throw new IllegalArgumentException();}
        catch(Exception ignored){throw new IllegalStateException("Slack 연결 자료를 읽지 못했습니다. 기존 자료를 보존하세요.");}
    }
    synchronized Status status(String account){
        document.check();var link=store.links().stream().filter(item->item.account().equals(account)).findFirst().orElse(null);
        boolean connected=link!=null&&usable(link);
        return new Status(settings.ready(),connected,connected?link.name():"",connected?link.expiresAt():"");
    }
    synchronized String start(String account){
        document.check();if(!settings.ready()||!active.test(account))throw new IllegalArgumentException("Slack 계정 연결 설정을 먼저 완료해 주세요.");
        byte[] bytes=new byte[32];random.nextBytes(bytes);String state=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var pending=new ArrayList<>(store.pending().stream().filter(item->!item.account().equals(account)&&Instant.parse(item.expiresAt()).isAfter(clock.instant())).toList());
        if(pending.size()>=1000)throw new IllegalArgumentException("연결 요청이 많습니다. 잠시 후 다시 시도하세요.");
        pending.add(new Pending(hash(state),account,clock.instant().plusSeconds(600).toString(),false));save(new Store(store.links(),List.copyOf(pending)));
        return "https://slack.com/oauth/v2/authorize?client_id="+encode(settings.clientId())+"&user_scope=chat%3Awrite&redirect_uri="+encode(settings.redirectUri())+"&team="+encode(settings.team())+"&state="+encode(state);
    }
    void complete(String state,String code){
        Pending pending;
        synchronized(this){
            document.check();if(!settings.ready()||state==null||!state.matches("[A-Za-z0-9_-]{43}"))throw new IllegalArgumentException("연결 요청을 확인하세요.");
            pending=store.pending().stream().filter(item->!item.claimed()&&item.hash().equals(hash(state))).findFirst().orElseThrow(()->new IllegalArgumentException("연결 요청이 만료됐습니다."));
            save(new Store(store.links(),store.pending().stream().map(item->item.hash().equals(pending.hash())?new Pending(item.hash(),item.account(),item.expiresAt(),true):item).toList()));
        }
        if(!Instant.parse(pending.expiresAt()).isAfter(clock.instant())||!active.test(pending.account())||code==null||code.isBlank()||code.length()>4096)throw new IllegalArgumentException("연결 요청이 만료됐습니다.");
        var identity=oauth.exchange(code,settings);
        if(!settings.team().equals(identity.team())||!identity.actor().matches("[UW][A-Z0-9]{7,}")||identity.token()==null||
                !(identity.token().startsWith("xoxp-")||identity.token().startsWith("xoxe.xoxp-"))||!active.test(pending.account()))throw new IllegalArgumentException("등록된 워크스페이스의 사용자 계정으로 연결해 주세요.");
        synchronized(this){
            document.check();
            if(store.pending().stream().noneMatch(item->item.claimed()&&item.hash().equals(pending.hash()))||!Instant.parse(pending.expiresAt()).isAfter(clock.instant()))
                throw new IllegalArgumentException("취소됐거나 만료된 연결 요청입니다.");
            if(store.links().stream().anyMatch(item->item.team().equals(identity.team())&&item.actor().equals(identity.actor())&&!item.account().equals(pending.account())))
                throw new IllegalArgumentException("이 Slack 계정은 다른 직원 계정에 연결돼 있습니다.");
            var link=new Link(pending.account(),identity.team(),identity.actor(),identity.name(),encrypt(identity.token(),pending.account(),identity.actor()),identity.expiresAt());
            var links=new ArrayList<>(store.links().stream().filter(item->!item.account().equals(pending.account())).toList());links.add(link);save(new Store(List.copyOf(links),store.pending().stream().filter(item->!item.hash().equals(pending.hash())).toList()));
        }
    }
    synchronized void disconnect(String account){document.check();save(new Store(store.links().stream().filter(item->!item.account().equals(account)).toList(),store.pending().stream().filter(item->!item.account().equals(account)).toList()));}
    synchronized boolean connectedActor(String team,String actor,String academy){document.check();return store.links().stream().anyMatch(item->item.team().equals(team)&&item.actor().equals(actor)&&usable(item)&&academyAllowed.test(item.account(),academy));}
    synchronized String tokenFor(String team,String actor,String academy){
        document.check();var link=store.links().stream().filter(item->item.team().equals(team)&&item.actor().equals(actor)).findFirst().orElse(null);
        if(link==null||!usable(link)||!academyAllowed.test(link.account(),academy))throw new SlackNewsGateway.Failure("본인의 Slack 계정 연결과 소속 학원을 확인한 뒤 다시 등록해 주세요.",false);
        return decrypt(link);
    }
    private boolean usable(Link link){
        if(!settings.ready()||!settings.team().equals(link.team())||!active.test(link.account())||(!link.expiresAt().isBlank()&&!Instant.parse(link.expiresAt()).isAfter(clock.instant())))return false;
        try{decrypt(link);return true;}catch(Exception ignored){return false;}
    }
    private String encrypt(String value,String account,String actor){
        try{byte[] iv=new byte[12];random.nextBytes(iv);var cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(Base64.getDecoder().decode(settings.encryptionKey()),"AES"),new GCMParameterSpec(128,iv));
            cipher.updateAAD((account+"|"+settings.team()+"|"+actor).getBytes(StandardCharsets.UTF_8));var encrypted=cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] combined=Arrays.copyOf(iv,iv.length+encrypted.length);System.arraycopy(encrypted,0,combined,iv.length,encrypted.length);return Base64.getEncoder().encodeToString(combined);
        }catch(Exception ignored){throw new IllegalStateException("Slack 사용자 토큰을 안전하게 저장하지 못했습니다.");}
    }
    private String decrypt(Link link){
        try{byte[] bytes=Base64.getDecoder().decode(link.encryptedToken());var cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(Base64.getDecoder().decode(settings.encryptionKey()),"AES"),new GCMParameterSpec(128,Arrays.copyOf(bytes,12)));
            cipher.updateAAD((link.account()+"|"+link.team()+"|"+link.actor()).getBytes(StandardCharsets.UTF_8));return new String(cipher.doFinal(Arrays.copyOfRange(bytes,12,bytes.length)),StandardCharsets.UTF_8);
        }catch(Exception ignored){throw new IllegalStateException("Slack 계정을 다시 연결해 주세요.");}
    }
    private void save(Store next){document.write(json.writeValueAsBytes(next));store=next;}
    private static String hash(String state){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(state.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException();}}
    private static String encode(String value){return URLEncoder.encode(value,StandardCharsets.UTF_8);}
}
