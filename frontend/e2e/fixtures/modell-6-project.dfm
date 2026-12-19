fact Project {
  duration;
  noOfPublications;
};
dimension partnerInstitutionName {
  partnerInstitutionName - partnerInstitutionCountry;
};
dimension fundingAgencyName {
  fundingAgencyName - fundingAgencyCountry;
};
dimension startMonth {
  startMonth - startYear;
};
dimension endMonth {
  endMonth - endYear;
};
dimension Professor {
  professor - {descriptive} name;
  professor - highestDegree;
  professor - jobTitle;
  professor - employedSinceYear;
  professor - nationality;
  professor - birthYear;
  professor - type;
  professor - habilitationYear;
  professor - instituteName - schoolName;
};
Project - partnerInstitutionName;
Project - fundingAgencyName;
Project - startMonth;
Project - endMonth;
Project -[principalInvestigator]- Professor;
