fact Thesis { duration; };
hierarchy month { month - year; };
dimension ThesisDetails {
  thesisDetails -[started]- {shared} month;
  thesisDetails (-[handedIn]-) {shared} month;
  thesisDetails =[graded]= {shared} month;
};
Thesis (-[author]-) ThesisDetails;
Thesis =[reviewer]= ThesisDetails;
