package kr.miraenow.management;

import java.util.List;

/** 사용자 제공 표의 전사본. 적용일은 전달되지 않아 소급 계산에 사용하지 않는다. */
final class TuitionCatalog {
    record Rate(String subject, String level, String course, int amount, String basis, String note) {}

    static List<Rate> forAcademy(String academyId) {
        return academyId.equals("a") ? RATES : List.of();
    }

    private static final List<Rate> RATES = List.of(
        new Rate("수학", "초등 3~4학년", "주 2회", 150000, "월 원비", ""),
        new Rate("수학", "초등 3~4학년", "주 3회", 180000, "월 원비", ""),
        new Rate("수학", "초등 5~6학년", "정규", 220000, "월 원비", ""),
        new Rate("수학", "중등", "정규", 320000, "월 원비", ""),
        new Rate("수학", "고등 1~2학년", "정규", 370000, "월 원비", ""),
        new Rate("수학", "고등 3학년", "정규", 400000, "월 원비", ""),
        new Rate("수학", "고등", "특강", 220000, "교습비", ""),
        new Rate("국어", "초등", "주 1회", 100000, "월 원비", "교재비 포함"),
        new Rate("국어", "초등", "주 2회", 180000, "월 원비", "교재비 포함"),
        new Rate("국어", "중등", "정규", 220000, "월 원비", "사용자 정정 반영: 210,000원 → 220,000원"),
        new Rate("국어", "고등 1~2학년", "정규", 280000, "월 원비", ""),
        new Rate("국어", "고등 3학년", "정규", 350000, "월 원비", ""),
        new Rate("과학", "중등", "정규", 180000, "월 원비", ""),
        new Rate("과학", "고등 1~2학년", "정규", 220000, "월 원비", ""),
        new Rate("과학", "고등 3학년", "정규", 250000, "월 원비", ""),
        new Rate("영어", "초등 3~4학년", "정규", 190000, "월 원비", ""),
        new Rate("영어", "초등 5~6학년", "정규", 220000, "월 원비", ""),
        new Rate("영어", "중등", "정규", 270000, "월 원비", ""),
        new Rate("영어", "고등 1학년", "정규", 300000, "월 원비", ""),
        new Rate("영어", "고등 2학년", "정규", 330000, "월 원비", ""),
        new Rate("영어", "고등 3학년", "정규", 380000, "월 원비", "")
    );
}
