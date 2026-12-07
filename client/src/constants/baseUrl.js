const configured = process.env.REACT_APP_API_URL;
export const baseUrl = configured === undefined ? "http://localhost:8080" : configured;
