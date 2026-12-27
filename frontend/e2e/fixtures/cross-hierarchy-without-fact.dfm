hierarchy curriculum {
    curriculum - school;
};

dimension Course {
    course - courseType;
    course - {descriptive} name;
    course - {descriptive} workload;
    course - {descriptive} hoursPerWeek;
    courseType - {cross} curriculum;
};

dimension d {
    w - {cross} curriculum;
};
