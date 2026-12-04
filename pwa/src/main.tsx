import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App';
import { logAuthorSignature } from './utils/authorSignature';
import './index.css';

logAuthorSignature();

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);
