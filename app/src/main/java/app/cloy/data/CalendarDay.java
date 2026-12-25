package app.cloy.data;

public class CalendarDay {
    public String dateIso;   // yyyy-MM-dd
    public int dayNo;        // 1..76
    public int dayOrder;     // 1..5
    public String note;      // optional

    public CalendarDay(String dateIso, int dayNo, int dayOrder, String note) {
        this.dateIso = dateIso;
        this.dayNo = dayNo;
        this.dayOrder = dayOrder;
        this.note = note == null ? "" : note;
    }
}
