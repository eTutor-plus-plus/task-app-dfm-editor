fact Sales {
  profit;
  quantity;
  {descriptive} clerk;
  {descriptive} comment;
};

dimension day {
  day - month - year;
};

dimension Customer {
  customer -[livesIn]- city;
};

Sales -[bookedOn]- day;
Sales -[boughtBy]- Customer;
