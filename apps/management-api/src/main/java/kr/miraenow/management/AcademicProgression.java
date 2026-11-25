package kr.miraenow.management;

import java.time.LocalDate;

final class AcademicProgression {
    record Result(String school,String grade,int academicYear,String status) {}
    static int academicYear(LocalDate day){return day.getYear()+(day.getMonthValue()==12?1:0);}
    static Result apply(String school,String grade,int year,String status,LocalDate day){
        if(!status.equals("ACTIVE"))return new Result(school,grade,year,status.equals("GRADUATED")?"WITHDRAWN":status);
        int target=academicYear(day);
        while(year<target){
            // 다음 12월을 맞은 기존 고3은 앞선 9월에 이미 졸업 대상이었다.
            if(grade.equals("고3"))return new Result(school,grade,year,"WITHDRAWN");
            if(grade.equals("초6")){grade="중1";school="";}
            else if(grade.equals("중3")){grade="고1";school="";}
            else grade=grade.substring(0,1)+(Integer.parseInt(grade.substring(1))+1);
            year++;
        }
        if(grade.equals("고3")&&day.getMonthValue()>=9&&day.getYear()>=year)status="WITHDRAWN";
        return new Result(school,grade,year,status);
    }
}
