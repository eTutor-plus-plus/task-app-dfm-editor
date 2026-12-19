fact Thesis {
  duration;
  finalGrade;
};
hierarchy month {
  month - year;
};
hierarchy schoolName {
  schoolName;
};
dimension ThesisDetails {
  thesisDetails - ects;
  thesisDetails -[started]- {shared} month;
  thesisDetails -[handedIn]- {shared} month;
  thesisDetails -[graded]- {shared} month;
  thesisDetails -[author]- matriculationNo - gender;
  thesisDetails -[author]- matriculationNo - nationality;
  thesisDetails -[author]- matriculationNo - birthYear;
  thesisDetails - curriculumName - earnedDegree;
  thesisDetails - curriculumName - yearIntroduced;
  thesisDetails - curriculumName - {shared} schoolName;
  thesisDetails -[supervisor]- professorEmployeeNo - highestDegree;
  thesisDetails -[supervisor]- professorEmployeeNo - jobTitle;
  thesisDetails -[supervisor]- professorEmployeeNo - employedSinceYear;
  thesisDetails -[supervisor]- professorEmployeeNo - professorNationality;
  thesisDetails -[supervisor]- professorEmployeeNo - professorBirthYear;
  thesisDetails -[supervisor]- professorEmployeeNo - type;
  thesisDetails -[supervisor]- professorEmployeeNo - habilitationYear;
  thesisDetails -[supervisor]- professorEmployeeNo - {descriptive} name;
  thesisDetails -[supervisor]- professorEmployeeNo - {descriptive} headOfInstitute;
  thesisDetails -[supervisor]- professorEmployeeNo - instituteName - {shared} schoolName;
};
Thesis - ThesisDetails;
