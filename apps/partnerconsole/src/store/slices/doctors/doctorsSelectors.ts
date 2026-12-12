import type { DoctorsState } from "./doctorsSlice";

export const selectDoctors = (state: { doctors: DoctorsState }) => state.doctors.list;
export const selectDoctorsSave = (state: { doctors: DoctorsState }) => state.doctors.save;
