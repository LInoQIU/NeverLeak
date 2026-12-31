package app.neverleak.android;

/** Date range used for the upcoming-bill summary (including overdue items). */
final class Home53Rules {
  static boolean withinWeek(String day,String now,String last){
    return day!=null && day.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") && day.compareTo(last)<=0;
  }
  private Home53Rules(){}
}
