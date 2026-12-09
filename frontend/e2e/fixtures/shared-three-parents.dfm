fact Sales { revenue; };
hierarchy year { year; };
dimension time {
  time - day - month - {shared} year;
  time - day - quarter - {shared} year;
  time - day - calendarWeek - {shared} year;
};
Sales - time;
