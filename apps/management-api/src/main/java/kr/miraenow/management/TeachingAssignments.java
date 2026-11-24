package kr.miraenow.management;

import java.util.List;

/** Primary responsibility and the person running a particular lesson are distinct. */
final class TeachingAssignments {
    static List<String> sectors(String academy) {
        return academy.equals("a")
            ? List.of("민성T", "도형T", "국어클", "국어정", "영어", "영어듣기", "과학")
            : List.of("수학", "국어클", "국어정", "영어", "영어듣기", "과학");
    }

    static String primary(String academy, String grade, String subject) {
        if (!academy.equals("a")) return "담당 미정";
        if (subject.equals("수학")) return grade.startsWith("초") || grade.equals("중1") ? "민성T" : "도형T";
        if (subject.equals("국어")) {
            if (List.of("초5", "초6", "중1", "중2", "중3").contains(grade)) return "선아T";
            if (List.of("초3", "초4", "고1", "고2", "고3").contains(grade)) return "원장님";
        }
        return "담당 미정";
    }

    static List<String> options(String academy, String subject) {
        return switch (subject) {
            case "수학" -> academy.equals("a") ? List.of("민성T", "도형T") : List.of("수학");
            case "국어" -> List.of("국어정", "국어클");
            case "영어" -> List.of("영어", "영어듣기");
            default -> List.of("과학");
        };
    }

    static String defaultSector(String academy, String grade, String subject) {
        return subject.equals("수학") && academy.equals("a") ? primary(academy, grade, subject) : options(academy, subject).getFirst();
    }

    static String defaultFacilitator(String academy, String grade, String subject, String sector) {
        return sector.equals("국어클") ? "국어 조교" : primary(academy, grade, subject);
    }
}
